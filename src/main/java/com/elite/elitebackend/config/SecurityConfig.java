
package com.elite.elitebackend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import jakarta.servlet.DispatcherType;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http
    ) throws Exception {

        http
                .csrf(csrf -> csrf.disable())

                .cors(cors ->
                        cors.configurationSource(corsConfigurationSource())
                )

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(
                                (request, response, exception) ->
                                        response.sendError(401, "No autenticado")
                        )
                        .accessDeniedHandler(
                                (request, response, exception) ->
                                        response.sendError(403, "Acceso denegado")
                        )
                )

                .authorizeHttpRequests(auth -> auth

                                .dispatcherTypeMatchers(
                                        DispatcherType.ERROR
                                ).permitAll()

                        // Peticiones CORS
                        .requestMatchers(
                                HttpMethod.OPTIONS, "/**"
                        ).permitAll()

                                // Registro, inicio de sesion y recuperacion
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/usuarios",
                                        "/api/usuarios/login",
                                        "/api/usuarios/recuperar-password",
                                        "/api/usuarios/restablecer-password"
                                ).permitAll()

                        // Catalogo publico
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/productos",
                                "/api/productos/**",
                                "/api/categorias",
                                "/api/categorias/**",
                                "/uploads/**"
                        ).permitAll()

                        // Administracion de productos
                        .requestMatchers(
                                "/api/productos",
                                "/api/productos/**",
                                "/api/categorias",
                                "/api/categorias/**"
                        ).hasRole("ADMIN")

                        // Usuarios: administradores
                        .requestMatchers(
                                "/api/usuarios",
                                "/api/usuarios/**"
                        ).hasRole("ADMIN")


// Crear pedidos: clientes y administradores
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/pedidos"
                                ).hasAnyRole("CLIENTE", "ADMIN")

// Consultar todos los pedidos: solo administrador
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/pedidos"
                                ).hasRole("ADMIN")

// Consultar un pedido individual
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/pedidos/*"
                                ).hasAnyRole("CLIENTE", "ADMIN")

// Otras operaciones: solo administrador
                                .requestMatchers(
                                        "/api/pedidos",
                                        "/api/pedidos/**"
                                ).hasRole("ADMIN")

                                // Favoritos de usuarios autenticados
                                .requestMatchers(
                                        "/api/favoritos",
                                        "/api/favoritos/**"
                                ).hasAnyRole("CLIENTE", "ADMIN")

                                // Bloquear rutas no autorizadas
                        .anyRequest().denyAll()
                )

                .addFilterBefore(
                        jwtAuthFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }

    // Evitar que el filtro JWT se registre dos veces
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtFilterRegistration(
            JwtAuthFilter filter
    ) {

        FilterRegistrationBean<JwtAuthFilter> registration =
                new FilterRegistrationBean<>(filter);

        registration.setEnabled(false);

        return registration;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {

        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(List.of(
                "https://fron-isa.vercel.app",
                "http://localhost:3000"
        ));

        configuration.setAllowedMethods(List.of(
                "GET",
                "POST",
                "PUT",
                "DELETE",
                "OPTIONS",
                "PATCH"
        ));

        configuration.setAllowedHeaders(List.of("*"));

        configuration.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", configuration);

        return source;
    }
}
