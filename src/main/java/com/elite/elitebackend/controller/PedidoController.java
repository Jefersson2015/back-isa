
package com.elite.elitebackend.controller;

import com.elite.elitebackend.model.*;
import com.elite.elitebackend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pedidos")
@CrossOrigin(origins = "*")
public class PedidoController {

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private PedidoDetalleRepository pedidoDetalleRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ProductoRepository productoRepository;

    private static final List<String> ESTADOS_VALIDOS =
            List.of("pendiente", "pagado", "enviado",
                    "entregado", "cancelado");

    // Obtener el usuario autenticado mediante JWT
    private Usuario obtenerUsuario(Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Debes iniciar sesion"
            );
        }

        return usuarioRepository
                .findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Usuario no encontrado"
                ));
    }

    // Comprobar si el usuario es administrador
    private boolean esAdministrador(Usuario usuario) {
        return "admin".equalsIgnoreCase(usuario.getRoll());
    }

    // Listar todos los pedidos: solo administrador
    @GetMapping
    public List<Pedido> listar(Authentication authentication) {

        Usuario usuario = obtenerUsuario(authentication);

        if (!esAdministrador(usuario)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Acceso exclusivo para administradores"
            );
        }

        return pedidoRepository.findAll(
                Sort.by(Sort.Direction.DESC, "fecha")
        );
    }

    // Consultar un pedido propio o como administrador
    @GetMapping("/{id}")
    public Pedido buscarPorId(
            @PathVariable Integer id,
            Authentication authentication
    ) {

        Usuario usuario = obtenerUsuario(authentication);

        Pedido pedido = pedidoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Pedido no encontrado"
                ));

        if (!esAdministrador(usuario) &&
                !usuario.getId().equals(pedido.getUsuario().getId())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No tienes permiso para consultar este pedido"
            );
        }

        return pedido;
    }

    // Crear un pedido
    @Transactional
    @PostMapping
    public Pedido crear(
            @RequestBody PedidoRequest request,
            Authentication authentication
    ) {

        // Identificar al usuario desde el token JWT
        Usuario usuario = obtenerUsuario(authentication);

        // Impedir pedidos a nombre de otros usuarios
        if (request.getIdUsuario() != null &&
                !usuario.getId().equals(request.getIdUsuario())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No puedes crear pedidos para otro usuario"
            );
        }

        // Validar datos obligatorios de envio
        String[] datosObligatorios = {
                request.getNombreCompleto(),
                request.getCorreo(),
                request.getDocumento(),
                request.getTelefono(),
                request.getDepartamento(),
                request.getMunicipio(),
                request.getDireccion(),
                request.getBarrio()
        };

        for (String dato : datosObligatorios) {

            if (dato == null || dato.isBlank() ||
                    dato.length() > 255) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Completa correctamente los datos de envio"
                );
            }
        }

        if (!request.getCorreo().matches(
                "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Correo electronico no valido"
            );
        }

        if (request.getInformacionAdicional() != null &&
                request.getInformacionAdicional().length() > 255) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La informacion adicional es demasiado larga"
            );
        }

        if (request.getItems() == null ||
                request.getItems().isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El carrito esta vacio"
            );
        }

        // Validar productos y cantidades antes de procesarlos
        for (ItemCarrito item : request.getItems()) {

            if (item == null ||
                    item.getIdProducto() == null ||
                    item.getIdProducto() <= 0 ||
                    item.getCantidad() <= 0) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Producto o cantidad no valida"
                );
            }

            if (item.getTalla() == null ||
                    item.getTalla().isBlank()) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Debes seleccionar una talla"
                );
            }
        }

        // Crear pedido
        Pedido pedido = new Pedido();

        pedido.setUsuario(usuario);
        pedido.setTotal(0.0);
        pedido.setEstado("pendiente");
        pedido.setFecha(LocalDateTime.now());

        // Guardar datos de envio
        pedido.setNombreCompleto(request.getNombreCompleto());
        pedido.setCorreo(request.getCorreo());
        pedido.setDocumento(request.getDocumento());
        pedido.setTelefono(request.getTelefono());
        pedido.setDepartamento(request.getDepartamento());
        pedido.setMunicipio(request.getMunicipio());
        pedido.setDireccion(request.getDireccion());
        pedido.setBarrio(request.getBarrio());
        pedido.setInformacionAdicional(
                request.getInformacionAdicional()
        );

        Pedido pedidoGuardado = pedidoRepository.save(pedido);

        List<PedidoDetalle> detalles = new ArrayList<>();

        double totalCalculado = 0.0;

        // Procesar productos en orden de ID
        List<ItemCarrito> itemsOrdenados =
                new ArrayList<>(request.getItems());

        itemsOrdenados.sort(
                java.util.Comparator.comparing(
                        ItemCarrito::getIdProducto
                )
        );

        for (ItemCarrito item : itemsOrdenados) {

            // Bloquear el producto durante la actualizacion
            Producto producto = productoRepository
                    .buscarPorIdConBloqueo(item.getIdProducto())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Producto no encontrado"
                    ));

            // Validar stock
            if (producto.getStock() == null ||
                    producto.getStock() < item.getCantidad()) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Stock insuficiente para: " +
                                producto.getNombre()
                );
            }

            // Validar precio
            if (producto.getPrecio() == null ||
                    !Double.isFinite(producto.getPrecio()) ||
                    producto.getPrecio() <= 0) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Precio no valido para: " +
                                producto.getNombre()
                );
            }

            // Validar talla disponible
            String tallaSeleccionada = item.getTalla().trim();

            boolean tallaValida =
                    producto.getTallas() != null &&
                            Arrays.stream(producto.getTallas().split(","))
                                    .map(String::trim)
                                    .anyMatch(talla ->
                                            talla.equalsIgnoreCase(
                                                    tallaSeleccionada
                                            )
                                    );

            if (!tallaValida) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Talla no disponible para: " +
                                producto.getNombre()
                );
            }

            // Calcular subtotal desde la base de datos
            double subtotal =
                    producto.getPrecio() * item.getCantidad();

            totalCalculado += subtotal;

            if (!Double.isFinite(totalCalculado)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Total del pedido no valido"
                );
            }

            // Crear detalle
            PedidoDetalle detalle = new PedidoDetalle();

            detalle.setPedido(pedidoGuardado);
            detalle.setProducto(producto);
            detalle.setCantidad(item.getCantidad());
            detalle.setTalla(tallaSeleccionada);
            detalle.setPrecioUnitario(producto.getPrecio());
            detalle.setSubtotal(subtotal);

            detalles.add(detalle);

            // Descontar inventario
            producto.setStock(
                    producto.getStock() - item.getCantidad()
            );

            productoRepository.save(producto);
        }

        // Comprobar que el total mostrado al cliente sigue vigente
        if (request.getTotal() == null ||
                !Double.isFinite(request.getTotal()) ||
                Math.abs(request.getTotal() - totalCalculado) > 0.01) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "El total del pedido ha cambiado. Actualiza el carrito"
            );
        }

        // Guardar detalles y total calculado
        pedidoDetalleRepository.saveAll(detalles);

        pedidoGuardado.setDetalles(detalles);
        pedidoGuardado.setTotal(totalCalculado);

        return pedidoRepository.save(pedidoGuardado);
    }

    // Cambiar estado: solo administrador
    @Transactional
    @PutMapping("/{id}/estado")
    public Pedido cambiarEstado(
            @PathVariable Integer id,
            @RequestBody Map<String, String> body,
            Authentication authentication
    ) {

        Usuario usuario = obtenerUsuario(authentication);

        if (!esAdministrador(usuario)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Solo el administrador puede cambiar estados"
            );
        }

        String nuevoEstado = body.get("estado");

        if (nuevoEstado == null ||
                !ESTADOS_VALIDOS.contains(nuevoEstado)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Estado no valido"
            );
        }

        Pedido pedido = pedidoRepository
                .buscarPorIdConBloqueo(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Pedido no encontrado"
                ));

        String estadoActual = pedido.getEstado();

        // Evitar procesar dos veces el mismo estado
        if (nuevoEstado.equals(estadoActual)) {
            return pedido;
        }

        // Validar el flujo de estados
        boolean cambioPermitido = switch (estadoActual) {

            case "pendiente" ->
                    nuevoEstado.equals("pagado") ||
                            nuevoEstado.equals("cancelado");

            case "pagado" ->
                    nuevoEstado.equals("enviado") ||
                            nuevoEstado.equals("cancelado");

            case "enviado" ->
                    nuevoEstado.equals("entregado");

            default -> false;
        };

        if (!cambioPermitido) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No se puede cambiar de " +
                            estadoActual + " a " + nuevoEstado
            );
        }

        // Devolver inventario si se cancela el pedido
        if ("cancelado".equals(nuevoEstado)) {

            List<PedidoDetalle> detallesOrdenados =
                    new ArrayList<>(pedido.getDetalles());

            detallesOrdenados.sort(
                    java.util.Comparator.comparing(
                            detalle -> detalle.getProducto().getId()
                    )
            );

            for (PedidoDetalle detalle : detallesOrdenados) {

                Producto producto = productoRepository
                        .buscarPorIdConBloqueo(
                                detalle.getProducto().getId()
                        )
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Producto no encontrado"
                        ));

                producto.setStock(
                        producto.getStock() + detalle.getCantidad()
                );

                productoRepository.save(producto);
            }
        }

        pedido.setEstado(nuevoEstado);

        return pedidoRepository.save(pedido);
    }
}
