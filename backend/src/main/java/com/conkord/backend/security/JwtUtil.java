package com.conkord.backend.security;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Utilitário para geração e validação de tokens JWT.
 */
@Component
public class JwtUtil {

    @Value("${jwt.secret:conkord-nexus-secret-key-change-in-production-min-256-bits}")
    private String secret;

    @Value("${jwt.expiration:3600000}") // 1 hora em milissegundos
    private Long expiration;

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes());
    }

    /**
     * Extrai o UUID do token JWT (armazenado no subject).
     */
    public String extractUuid(String token) {
        return extractClaim(token, Claims::getSubject);
    }
    
    /**
     * @deprecated Use extractUuid() - mantido para compatibilidade
     */
    @Deprecated
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    /**
     * Extrai a data de expiração do token.
     */
    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    /**
     * Extrai um claim específico do token.
     */
    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    /**
     * Extrai todos os claims do token.
     */
    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Verifica se o token está expirado.
     */
    private Boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    /**
     * Gera um token JWT para o user usando UUID.
     */
    public String generateToken(String uuid) {
        Map<String, Object> claims = new HashMap<>();
        return createToken(claims, uuid);
    }
    
    /**
     * Gera um token JWT para o user (UUID + username nos claims).
     */
    public String generateToken(String uuid, String username) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("username", username);
        return createToken(claims, uuid);
    }

    /**
     * Cria o token JWT com claims e subject.
     */
    private String createToken(Map<String, Object> claims, String subject) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expiration);

        return Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * Valida o token JWT verificando UUID e expiração.
     */
    public Boolean validateToken(String token, String uuid) {
        final String tokenUuid = extractUuid(token);
        return (tokenUuid.equals(uuid) && !isTokenExpired(token));
    }
}
