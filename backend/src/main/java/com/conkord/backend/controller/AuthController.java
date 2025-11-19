package com.conkord.backend.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.conkord.backend.dto.JwtResponse;
import com.conkord.backend.dto.LoginRequest;
import com.conkord.backend.dto.RegisterRequest;
import com.conkord.backend.dto.RegisterResponse;
import com.conkord.backend.security.JwtUtil;
import com.conkord.backend.service.UserService;

import jakarta.validation.Valid;

/**
 * Controller para autenticação e geração de tokens JWT.
 */
@RestController
@RequestMapping("/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtUtil jwtUtil;
    
    @Autowired
    private UserService userService;

    /**
     * Endpoint de login que retorna um token JWT.
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest loginRequest) {
        try {
            // Autenticar user
            Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                    loginRequest.getUsername(),
                    loginRequest.getPassword()
                )
            );

            // Gerar token JWT
            UserDetails userDetails = (UserDetails) authentication.getPrincipal();
            com.conkord.backend.security.CustomUserDetails customUserDetails = 
                (com.conkord.backend.security.CustomUserDetails) userDetails;
            String token = jwtUtil.generateToken(customUserDetails.getUuid(), customUserDetails.getUsername());

            // Criar cookie HttpOnly seguro
            ResponseCookie jwtCookie = ResponseCookie.from("jwt_token", token)
                    .httpOnly(true)
                    .secure(false) // TODO: Alterar para true em produção (HTTPS)
                    .path("/")
                    .maxAge(3600) // 1 hora
                    .sameSite("Lax")
                    .build();

            // Retornar resposta com cookie (sem token no body)
            JwtResponse response = new JwtResponse(
                null, // Token não vai no body por segurança
                userDetails.getUsername(),
                3600L // 1 hora em segundos
            );

            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, jwtCookie.toString())
                    .body(response);

        } catch (BadCredentialsException e) {
            return ResponseEntity.status(401).body("Credenciais inválidas");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Erro ao processar login: " + e.getMessage());
        }
    }

    /**
     * Endpoint de registo de novos utilizadores.
     */
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest registerRequest) {
        try {
            logger.info("Received registration request for username: {}", registerRequest.username());
            RegisterResponse response = userService.registerUser(registerRequest);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            logger.warn("Registration failed: {}", e.getMessage());
            return ResponseEntity.status(400).body(e.getMessage());
        } catch (Exception e) {
            logger.error("Unexpected error during registration", e);
            return ResponseEntity.status(500).body("Ocorreu um erro inesperado. Por favor, contacte o suporte.");
        }
    }

    /**
     * Endpoint para validar se o token ainda é válido.
     */
    @GetMapping("/validate")
    public ResponseEntity<?> validateToken(@RequestHeader("Authorization") String authHeader) {
        try {
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7);
                String uuid = jwtUtil.extractUuid(token);
                
                if (jwtUtil.validateToken(token, uuid)) {
                    return ResponseEntity.ok().body("Token válido");
                }
            }
            return ResponseEntity.status(401).body("Token inválido");
        } catch (Exception e) {
            return ResponseEntity.status(401).body("Token inválido: " + e.getMessage());
        }
    }

    /**
     * Endpoint de logout que limpa o cookie JWT.
     */
    @PostMapping("/logout")
    public ResponseEntity<?> logout() {
        // Criar cookie expirado para limpar
        ResponseCookie jwtCookie = ResponseCookie.from("jwt_token", "")
                .httpOnly(true)
                .secure(false) // TODO: Alterar para true em produção
                .path("/")
                .maxAge(0)
                .sameSite("Lax")
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtCookie.toString())
                .body("Logout realizado com sucesso");
    }
}
