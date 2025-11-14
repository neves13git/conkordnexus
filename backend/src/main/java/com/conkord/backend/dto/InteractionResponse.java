package com.conkord.backend.dto;

import java.time.OffsetDateTime;
public record InteractionResponse(
        Long chatId,
        String userMessage,
        String aiMessage,
        OffsetDateTime createdAt
) {
}

