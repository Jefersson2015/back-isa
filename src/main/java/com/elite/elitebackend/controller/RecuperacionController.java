package com.elite.elitebackend.controller;

import com.elite.elitebackend.model.Usuario;
import com.elite.elitebackend.model.TokenRecuperacion;
import com.elite.elitebackend.repository.UsuarioRepository;
import com.elite.elitebackend.repository.TokenRecuperacionRepository;
import com.elite.elitebackend.service.CorreoService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/usuarios")
public class RecuperacionController {

    private final UsuarioRepository usuarioRepository;
    private final TokenRecuperacionRepository tokenRepository;
    private final CorreoService correoService;

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    private final SecureRandom secureRandom = new SecureRandom();

    public RecuperacionController(
            UsuarioRepository usuarioRepository,
            TokenRecuperacionRepository tokenRepository,
            CorreoService correoService
    ) {
        this.usuarioRepository = usuarioRepository;
        this.tokenRepository = tokenRepository;
        this.correoService = correoService;
    }

    // Generar token seguro
    private String generarToken() {

        byte[] bytes = new byte[32];

        secureRandom.nextBytes(bytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    // Guardar solamente el hash del token
    private String calcularHash(String token) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            return HexFormat.of().formatHex(
                    digest.digest(
                            token.getBytes(StandardCharsets.UTF_8)
                    )
            );

        } catch (Exception e) {
            throw new IllegalStateException(
                    "No se pudo generar el hash", e
            );
        }
    }

    // SOLICITAR RECUPERACION
    @Transactional
    @PostMapping("/recuperar-password")
    public ResponseEntity<?> recuperarPassword(
            @RequestBody Map<String, String> body
    ) {

        String correo = body.get("correo");

        if (correo == null || correo.isBlank()
                || correo.length() > 255) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ingresa un correo válido"
            );
        }

        Map<String, String> respuesta = Map.of(
                "mensaje",
                "Si el correo está registrado, recibirás un enlace de recuperación."
        );

        Optional<Usuario> usuarioOpt =
                usuarioRepository.buscarPorUsernameConBloqueo(
                        correo.trim()
                );

        // No revelar si una cuenta existe
        if (usuarioOpt.isEmpty()) {
            return ResponseEntity.ok(respuesta);
        }

        Usuario usuario = usuarioOpt.get();

        Optional<TokenRecuperacion> existente =
                tokenRepository.findByUsuarioId(usuario.getId());

        LocalDateTime ahora = LocalDateTime.now();

        // Evitar solicitudes repetidas durante dos minutos
        if (existente.isPresent()
                && existente.get().getFechaCreacion()
                .plusMinutes(2).isAfter(ahora)) {

            return ResponseEntity.ok(respuesta);
        }

        String token = generarToken();

        TokenRecuperacion recuperacion =
                existente.orElseGet(TokenRecuperacion::new);

        recuperacion.setUsuario(usuario);
        recuperacion.setTokenHash(calcularHash(token));
        recuperacion.setFechaCreacion(ahora);
        recuperacion.setExpiracion(ahora.plusMinutes(15));
        recuperacion.setUtilizado(false);

        tokenRepository.saveAndFlush(recuperacion);

        try {

            correoService.enviarRecuperacion(
                    usuario.getUsername(),
                    token
            );

        } catch (Exception e) {

            System.err.println(
                    "Error al enviar correo de recuperacion: "
                            + e.getClass().getSimpleName()
            );

            if (e instanceof org.springframework.web.client.RestClientResponseException error) {
                System.err.println(
                        "Estado HTTP de Brevo: " + error.getStatusCode()
                );
            }

            recuperacion.setUtilizado(true);
            tokenRepository.save(recuperacion);
        }

        return ResponseEntity.ok(respuesta);
    }

    // RESTABLECER CONTRASEÑA
    @Transactional
    @PostMapping("/restablecer-password")
    public ResponseEntity<?> restablecerPassword(
            @RequestBody Map<String, String> body
    ) {

        String token = body.get("token");
        String password = body.get("password");

        if (token == null
                || !token.matches("[A-Za-z0-9_-]{43}")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El enlace no es válido"
            );
        }

        if (password == null
                || password.isBlank()
                || password.length() < 8
                || password.getBytes(
                StandardCharsets.UTF_8
        ).length > 72) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La contraseña debe tener mínimo 8 caracteres y máximo 72 bytes"
            );
        }

        TokenRecuperacion recuperacion =
                tokenRepository.findByTokenHash(
                        calcularHash(token)
                ).orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "El enlace no es válido"
                        )
                );

        if (recuperacion.isUtilizado()
                || !recuperacion.getExpiracion()
                .isAfter(LocalDateTime.now())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El enlace ha expirado o ya fue utilizado"
            );
        }

        Usuario usuario = recuperacion.getUsuario();

        usuario.setPassword(
                passwordEncoder.encode(password)
        );

        usuarioRepository.save(usuario);

        recuperacion.setUtilizado(true);

        tokenRepository.save(recuperacion);

        return ResponseEntity.ok(
                Map.of(
                        "mensaje",
                        "Contraseña actualizada correctamente"
                )
        );
    }
}