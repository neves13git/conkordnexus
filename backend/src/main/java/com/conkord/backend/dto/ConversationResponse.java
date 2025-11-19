package com.conkord.backend.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * DTO para resposta de uma conversação completa com histórico.
 */
public record ConversationResponse(
        Long conversationId,
        String title,
        Boolean isActive,
        List<MessageDto> messages,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
