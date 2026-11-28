
package com.elite.elitebackend.controller;

import com.elite.elitebackend.model.Cliente;
import com.elite.elitebackend.model.Usuario;
import com.elite.elitebackend.model.UsuarioResponse;
import com.elite.elitebackend.repository.ClienteRepository;
import com.elite.elitebackend.repository.UsuarioRepository;
import com.elite.elitebackend.util.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/usuarios")
@CrossOrigin(origins = "*")
public class UsuarioController {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private JwtUtil jwtUtil;

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    // REGISTRAR CLIENTE
    @Transactional
    @PostMapping
    public UsuarioResponse crear(@RequestBody Usuario datos) {

        String username = datos.getUsername();
        String password = datos.getPassword();

        if (username == null || username.isBlank()
                || password == null || password.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El correo y la contraseña son obligatorios"
            );
        }

        username = username.trim();

        if (username.length() > 255 ||
                !username.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ingresa un correo electrónico válido"
            );
        }

        if (password.length() < 8 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La contraseña debe tener al menos 8 caracteres y máximo 72 bytes"
            );
        }

        if (usuarioRepository.findByUsername(username).isPresent()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "El correo ya está registrado"
            );
        }

        // Crear cliente asociado
        Cliente cliente = new Cliente();
        cliente.setCorreo(username);
        cliente.setNombre("Cliente Registrado");
        cliente.setTelefono("Sin especificar");

        Cliente clienteGuardado = clienteRepository.save(cliente);

        // Crear un usuario nuevo sin aceptar IDs ni roles externos
        Usuario usuario = new Usuario();

        usuario.setUsername(username);
        usuario.setPassword(passwordEncoder.encode(password));
        usuario.setRoll("cliente");
        usuario.setCliente(clienteGuardado);

        Usuario usuarioGuardado = usuarioRepository.save(usuario);

        return new UsuarioResponse(usuarioGuardado);
    }

    // INICIAR SESION
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Usuario credenciales) {

        if (credenciales.getUsername() == null ||
                credenciales.getPassword() == null) {

            return ResponseEntity.badRequest().body(
                    Map.of("mensaje", "Completa las credenciales")
            );
        }

        Optional<Usuario> usuarioOpt =
                usuarioRepository.findByUsername(
                        credenciales.getUsername().trim()
                );

        if (usuarioOpt.isPresent()) {

            Usuario usuario = usuarioOpt.get();

            boolean esValida = passwordEncoder.matches(
                    credenciales.getPassword(),
                    usuario.getPassword()
            );

            if (esValida) {

                String token = jwtUtil.generarToken(
                        usuario.getUsername(),
                        usuario.getRoll()
                );

                Map<String, Object> respuesta = new HashMap<>();

                respuesta.put("token", token);
                respuesta.put("usuario", new UsuarioResponse(usuario));

                return ResponseEntity.ok(respuesta);
            }
        }

        return ResponseEntity.status(401).body(
                Map.of("mensaje", "Correo o contraseña incorrectos")
        );
    }

    // LISTAR USUARIOS
    @GetMapping
    public List<UsuarioResponse> listar() {

        return usuarioRepository.findAll()
                .stream()
                .map(UsuarioResponse::new)
                .toList();
    }
}
