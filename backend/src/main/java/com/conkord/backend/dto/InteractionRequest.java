package com.conkord.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InteractionRequest(
        @NotBlank
        @Size(max = 4096)
        String message,
        Long conversationId
) {
}

