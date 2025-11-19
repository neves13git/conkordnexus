package com.conkord.backend.client.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record MiddlewareResponseDto(
        @JsonProperty("ai_message")
        String aiMessage,
        String reasoning,
        @JsonProperty("prompt_tokens")
        Integer promptTokens,
        @JsonProperty("completion_tokens")
        Integer completionTokens,
        @JsonProperty("total_tokens")
        Integer totalTokens,
        String model
) {
}

