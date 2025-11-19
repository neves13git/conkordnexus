package com.conkord.backend.dto;

/**
 * DTO para resposta de registo bem-sucedido.
 */
public record RegisterResponse(
        String uuid,
        String username,
        String email,
        String role,
        String message
) {
}
