package com.conkord.backend.controller;

import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.conkord.backend.dto.ConversationListItem;
import com.conkord.backend.dto.ConversationResponse;
import com.conkord.backend.dto.InteractionRequest;
import com.conkord.backend.dto.InteractionResponse;
import com.conkord.backend.dto.MessageDto;
import com.conkord.backend.model.Conversation;
import com.conkord.backend.security.CustomUserDetails;
import com.conkord.backend.service.ConversationService;
import com.conkord.backend.service.RateLimitService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/assistant")
public class AssistantController {

    private static final Logger logger = LoggerFactory.getLogger(AssistantController.class);

    private final ConversationService conversationService;
    private final RateLimitService rateLimitService;

    public AssistantController(ConversationService conversationService,
                               RateLimitService rateLimitService) {
        this.conversationService = conversationService;
        this.rateLimitService = rateLimitService;
    }

    /**
     * Endpoint para enviar mensagem (criar nova conversa ou continuar existente).
     */
    @PostMapping("/query")
    public ResponseEntity<InteractionResponse> queryAssistant(
            @Valid @RequestBody InteractionRequest request,
            Authentication authentication) {
        // Extrair UUID do token JWT
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String userUuid = userDetails.getUuid();
        
        logger.info("Received query request - conversationId: {}, user: {}, message preview: {}",
                request.conversationId(), userUuid, request.message().substring(0, Math.min(50, request.message().length())));
        
        InteractionResponse response = conversationService.processMessage(request, userUuid);
        
        logger.debug("Query processed successfully - conversationId: {}", response.conversationId());
        return ResponseEntity.ok(response);
    }

    /**
     * Lista todas as conversações ativas do utilizador autenticado.
     */
    @GetMapping("/conversations")
    public ResponseEntity<List<ConversationListItem>> listConversations(Authentication authentication) {
        // Extrair UUID do token JWT
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String userUuid = userDetails.getUuid();
        
        logger.info("Listing conversations for user: {}", userUuid);
        
        List<Conversation> conversations = conversationService.listActiveConversations(userUuid);
        
        List<ConversationListItem> items = conversations.stream()
                .map(conv -> {
                    // Usar método do service que não causa lazy loading
                    long messageCount = conversationService.getMessageCount(conv);
                    String preview = messageCount > 0 
                            ? "Conversa com " + messageCount + " mensagens" 
                            : "Sem mensagens";
                    
                    return new ConversationListItem(
                            conv.getId(),
                            conv.getTitle(),
                            (int) messageCount,
                            preview,
                            conv.getUpdatedAt()
                    );
                })
                .collect(Collectors.toList());
        
        logger.debug("Found {} active conversations", items.size());
        return ResponseEntity.ok(items);
    }

    /**
     * Obtém uma conversação completa com todo o histórico de mensagens.
     */
    @GetMapping("/conversations/{id}")
    public ResponseEntity<ConversationResponse> getConversation(
            @PathVariable Long id,
            Authentication authentication) {
        // Extrair UUID do token JWT
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String userUuid = userDetails.getUuid();
        
        logger.info("Fetching conversation: {} for user: {}", id, userUuid);
        
        try {
            Conversation conversation = conversationService.getConversation(id, userUuid);
            
            List<MessageDto> messageDtos = conversation.getMessages().stream()
                    .map(msg -> new MessageDto(
                            msg.getId(),
                            msg.getRole(),
                            msg.getContent(),
                            msg.getReasoning(),
                            msg.getSequenceNumber(),
                            msg.getCreatedAt()
                    ))
                    .collect(Collectors.toList());
            
            ConversationResponse response = new ConversationResponse(
                    conversation.getId(),
                    conversation.getTitle(),
                    conversation.getIsActive(),
                    messageDtos,
                    conversation.getCreatedAt(),
                    conversation.getUpdatedAt()
            );
            
            logger.debug("Conversation {} has {} messages", id, messageDtos.size());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error fetching conversation {}: {}", id, e.getMessage(), e);
            throw e;  // Re-throw para o GlobalExceptionHandler tratar
        }
    }

    /**
     * Deleta uma conversação (soft delete).
     */
    @DeleteMapping("/conversations/{id}")
    public ResponseEntity<Void> deleteConversation(
            @PathVariable Long id,
            Authentication authentication) {
        // Extrair UUID do token JWT
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String userUuid = userDetails.getUuid();
        
        logger.info("Deleting conversation: {} for user: {}", id, userUuid);
        
        conversationService.deleteConversation(id, userUuid);
        
        return ResponseEntity.noContent().build();
    }

    /**
     * Atualiza o título de uma conversação.
     */
    @PatchMapping("/conversations/{id}")
    public ResponseEntity<ConversationResponse> updateConversationTitle(
            @PathVariable Long id,
            @RequestBody UpdateTitleRequest request,
            Authentication authentication) {
        // Extrair UUID do token JWT
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String userUuid = userDetails.getUuid();
        
        logger.info("Updating title for conversation {}: {} by user: {}", id, request.title(), userUuid);
        
        Conversation conversation = conversationService.updateTitle(id, request.title(), userUuid);
        
        List<MessageDto> messageDtos = conversation.getMessages().stream()
                .map(msg -> new MessageDto(
                        msg.getId(),
                        msg.getRole(),
                        msg.getContent(),
                        msg.getReasoning(),
                        msg.getSequenceNumber(),
                        msg.getCreatedAt()
                ))
                .collect(Collectors.toList());
        
        ConversationResponse response = new ConversationResponse(
                conversation.getId(),
                conversation.getTitle(),
                conversation.getIsActive(),
                messageDtos,
                conversation.getCreatedAt(),
                conversation.getUpdatedAt()
        );
        
        return ResponseEntity.ok(response);
    }

    /**
     * Endpoint para obter estatísticas de consumo do utilizador.
     */
    @GetMapping("/usage")
    public ResponseEntity<RateLimitService.UsageStats> getUserUsage(Authentication authentication) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String userUuid = userDetails.getUuid();
        
        logger.info("Getting usage stats for user: {}", userUuid);
        
        RateLimitService.UsageStats stats = rateLimitService.getUserUsageStats(userUuid);
        return ResponseEntity.ok(stats);
    }

    /**
     * DTO para atualização de título.
     */
    public record UpdateTitleRequest(String title) {}
}

