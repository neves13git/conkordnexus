package com.conkord.backend.dto;

/**
 * Resposta do middleware incluindo métricas de tokens.
 */
public record MiddlewareResponse(
        String aiMessage,
        String reasoning,
        TokenMetrics tokenMetrics
) {
    public record TokenMetrics(
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            String model
    ) {}
}
