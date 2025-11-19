package com.conkord.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO para pedido de registo de novo utilizador.
 */
public record RegisterRequest(
        @NotBlank(message = "Username é obrigatório")
        @Size(min = 3, max = 50, message = "Username deve ter entre 3 e 50 caracteres")
        String username,
        
        @NotBlank(message = "Password é obrigatória")
        @Size(min = 6, message = "Password deve ter no mínimo 6 caracteres")
        String password,
        
        @Email(message = "Email inválido")
        String email
) {
}
