package com.conkord.backend.dto;

import java.time.OffsetDateTime;

/**
 * Resposta de uma interação com o assistente, incluindo métricas de tokens.
 */
public record InteractionResponse(
        Long conversationId,
        String userMessage,
        String aiMessage,
        OffsetDateTime createdAt,
        TokenMetrics tokenMetrics  // Métricas de consumo de tokens
) {
    /**
     * DTO aninhado para métricas de tokens.
     */
    public record TokenMetrics(
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            Double costEur
    ) {}
}

