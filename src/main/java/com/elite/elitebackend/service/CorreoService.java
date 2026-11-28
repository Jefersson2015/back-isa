package com.elite.elitebackend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.util.List;
import java.util.Map;

@Service
public class CorreoService {

    @Value("${BREVO_API_KEY:}")
    private String apiKey;

    @Value("${BREVO_SENDER_EMAIL:}")
    private String remitente;

    @Value("${FRONTEND_URL:http://localhost:3000}")
    private String frontendUrl;

    private final RestClient restClient;

    public CorreoService() {
        SimpleClientHttpRequestFactory factory =
                new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(10000);
        factory.setReadTimeout(15000);

        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public void enviarRecuperacion(String destinatario, String token) {

        if (apiKey.isBlank() || remitente.isBlank()) {
            throw new IllegalStateException(
                    "El servicio de correo no está configurado"
            );
        }

        String enlace = frontendUrl.replaceAll("/+$", "")
                + "/restablecer-password?token=" + token;

        String contenido = """
                <div style="font-family:Arial,sans-serif;
                            max-width:520px;margin:auto;
                            padding:30px;border:1px solid #ddd;
                            border-radius:12px;">

                    <h1 style="color:#1E3A8A;text-align:center;">
                        ELITE SHOES
                    </h1>

                    <h2>Recuperación de contraseña</h2>

                    <p>Hola,</p>

                    <p>Hemos recibido una solicitud para
                    restablecer la contraseña de tu cuenta.</p>

                    <p>Presiona el siguiente botón para
                    crear una nueva contraseña.</p>

                    <div style="text-align:center;margin:30px 0;">
                        <a href="%s"
                           style="background:#1E3A8A;color:white;
                           padding:14px 24px;border-radius:8px;
                           text-decoration:none;display:inline-block;">
                            Restablecer contraseña
                        </a>
                    </div>

                    <p>Este enlace es válido durante 15 minutos
                    y solamente puede utilizarse una vez.</p>

                    <p>Si no solicitaste este cambio,
                    puedes ignorar este mensaje.</p>

                    <hr>

                    <p style="color:#777;font-size:12px;">
                        Elite Shoes - Proyecto SENA
                    </p>
                </div>
                """.formatted(enlace);

        Map<String, Object> body = Map.of(
                "sender", Map.of(
                        "name", "Elite Shoes",
                        "email", remitente
                ),
                "to", List.of(
                        Map.of("email", destinatario)
                ),
                "subject", "Recupera tu contraseña - Elite Shoes",
                "htmlContent", contenido
        );

        restClient.post()
                .uri("https://api.brevo.com/v3/smtp/email")
                .header("api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }
}