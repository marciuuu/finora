package com.finora.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.infrastructure.web.ProblemDetailFactory;
import com.finora.infrastructure.web.ProblemDetailFactory.ProblemSpec;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    private final ProblemDetailFactory problemDetailFactory;
    private final ObjectMapper objectMapper;

    public SecurityConfig(ProblemDetailFactory problemDetailFactory, ObjectMapper objectMapper) {
        this.problemDetailFactory = problemDetailFactory;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, authException) ->
                                writeProblem(request, response, new ProblemSpec(
                                        HttpStatus.UNAUTHORIZED,
                                        "unauthorized",
                                        "UNAUTHORIZED",
                                        "Não autenticado",
                                        "Autenticação obrigatória para acessar este recurso."
                                ))
                        )
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeProblem(request, response, new ProblemSpec(
                                        HttpStatus.FORBIDDEN,
                                        "forbidden",
                                        "FORBIDDEN",
                                        "Acesso negado",
                                        "Você não tem permissão para acessar este recurso."
                                ))
                        )
                )
                .build();
    }

    private void writeProblem(
            HttpServletRequest request,
            HttpServletResponse response,
            ProblemSpec spec
    ) throws IOException {
        ProblemDetail problem = problemDetailFactory.create(spec, request);
        response.setStatus(spec.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problem);
    }
}
