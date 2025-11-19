package com.conkord.backend.dto;

import java.time.OffsetDateTime;

import com.conkord.backend.model.MessageRole;

/**
 * DTO para uma mensagem individual.
 */
public record MessageDto(
        Long id,
        MessageRole role,
        String content,
        String reasoning,
        Integer sequenceNumber,
        OffsetDateTime createdAt
) {
}
