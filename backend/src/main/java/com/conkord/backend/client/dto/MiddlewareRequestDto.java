package com.conkord.backend.client.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record MiddlewareRequestDto(
        @JsonProperty("chat_id")
        Long chatId,
        String message
) {
}

