
package com.elite.elitebackend.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;

@Component
public class JwtUtil {

    private final SecretKey SECRET_KEY;

    public JwtUtil(@Value("${JWT_SECRET}") String secret) {
        this.SECRET_KEY = Keys.hmacShaKeyFor(
                Decoders.BASE64.decode(secret)
        );
    }

    // Generar token
    public String generarToken(String username, String rol) {
        return Jwts.builder()
                .subject(username)
                .claim("rol", rol)
                .issuedAt(new Date())
                .expiration(new Date(
                        System.currentTimeMillis() + 1000 * 60 * 60 * 10
                ))
                .signWith(SECRET_KEY)
                .compact();
    }

    // Validar token
    public Claims validarToken(String token) {
        return Jwts.parser()
                .verifyWith(SECRET_KEY)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extraerUsername(String token) {
        return validarToken(token).getSubject();
    }

    public String extraerRol(String token) {
        return validarToken(token).get("rol", String.class);
    }
}
