package com.elite.elitebackend.controller;

import com.elite.elitebackend.model.Favorito;
import com.elite.elitebackend.model.Producto;
import com.elite.elitebackend.model.Usuario;
import com.elite.elitebackend.repository.FavoritoRepository;
import com.elite.elitebackend.repository.ProductoRepository;
import com.elite.elitebackend.repository.UsuarioRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/favoritos")
public class FavoritoController {

    @Autowired
    private FavoritoRepository favoritoRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ProductoRepository productoRepository;

    // Obtener el usuario autenticado mediante JWT
    private Usuario obtenerUsuario(
            Authentication authentication
    ) {

        if (authentication == null ||
                !authentication.isAuthenticated()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Debes iniciar sesion"
            );
        }

        return usuarioRepository
                .findByUsername(authentication.getName())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Usuario no encontrado"
                        )
                );
    }

    // Consultar mis favoritos
    @GetMapping
    public List<Producto> listar(
            Authentication authentication
    ) {

        Usuario usuario = obtenerUsuario(authentication);

        return favoritoRepository.listarProductosFavoritos(
                usuario.getId()
        );
    }

    // Agregar producto a favoritos
    @Transactional
    @PostMapping("/{idProducto}")
    public ResponseEntity<?> agregar(
            @PathVariable Integer idProducto,
            Authentication authentication
    ) {

        Usuario usuario = obtenerUsuario(authentication);

        Producto producto = productoRepository
                .buscarPorIdConBloqueo(idProducto)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Producto no encontrado"
                        )
                );

        boolean existe = favoritoRepository
                .existsByUsuario_IdAndProducto_Id(
                        usuario.getId(),
                        idProducto
                );

        if (!existe) {

            Favorito favorito = new Favorito();

            favorito.setUsuario(usuario);
            favorito.setProducto(producto);

            favoritoRepository.save(favorito);
        }

        return ResponseEntity.ok(
                Map.of(
                        "mensaje", "Producto agregado a favoritos",
                        "favorito", true
                )
        );
    }

    // Eliminar producto de favoritos
    @Transactional
    @DeleteMapping("/{idProducto}")
    public ResponseEntity<?> eliminar(
            @PathVariable Integer idProducto,
            Authentication authentication
    ) {

        Usuario usuario = obtenerUsuario(authentication);

        favoritoRepository
                .deleteByUsuario_IdAndProducto_Id(
                        usuario.getId(),
                        idProducto
                );

        return ResponseEntity.ok(
                Map.of(
                        "mensaje", "Producto eliminado de favoritos",
                        "favorito", false
                )
        );
    }
}