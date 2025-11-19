package com.conkord.backend.dto;

/**
 * DTO para listagem de conversações (sem mensagens completas).
 */
public record ConversationListItem(
        Long conversationId,
        String title,
        int messageCount,
        String lastMessagePreview,
        java.time.OffsetDateTime updatedAt
) {
}
