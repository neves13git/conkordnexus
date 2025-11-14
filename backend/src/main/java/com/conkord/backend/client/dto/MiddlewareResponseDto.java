package com.conkord.backend.client.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record MiddlewareResponseDto(
        @JsonProperty("chat_id")
        Long chatId,
        @JsonProperty("ai_message")
        String aiMessage,
        String reasoning
) {
}

