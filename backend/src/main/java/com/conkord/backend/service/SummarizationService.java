package com.conkord.backend.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.conkord.backend.client.MiddlewareClient;
import com.conkord.backend.model.Conversation;
import com.conkord.backend.model.Message;
import com.conkord.backend.model.MessageRole;
import com.conkord.backend.repository.ConversationRepository;
import com.conkord.backend.repository.MessageRepository;

/**
 * Service para gestão de Incremental Summarization.
 * Cria resumos progressivos das mensagens antigas para reduzir tokens.
 */
@Service
public class SummarizationService {

    private static final Logger logger = LoggerFactory.getLogger(SummarizationService.class);
    
    // Configurações de summarization
    private static final int SLIDING_WINDOW_SIZE = 10; // Mensagens recentes mantidas completas
    private static final int SUMMARIZATION_THRESHOLD = 15; // Iniciar summarization após 15 mensagens (10 window + 5 batch)
    private static final int SUMMARIZATION_BATCH = 5; // Resumir 5 mensagens de cada vez

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final MiddlewareClient middlewareClient;

    public SummarizationService(ConversationRepository conversationRepository,
                                MessageRepository messageRepository,
                                MiddlewareClient middlewareClient) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.middlewareClient = middlewareClient;
    }

    /**
     * Verifica se a conversa precisa de summarization e executa se necessário.
     * 
     * @param conversation A conversa a verificar
     * @return true se summarization foi executada, false caso contrário
     */
    @Transactional
    public boolean checkAndSummarize(Conversation conversation) {
        long totalMessagesLong = messageRepository.countByConversation(conversation);
        int totalMessages = (int) totalMessagesLong;
        Integer summaryUpTo = conversation.getSummaryUpToSequence();
        int summarizedUpTo = summaryUpTo != null ? summaryUpTo : 0;

        // Calcular quantas mensagens ainda não foram resumidas
        int unsummarizedCount = totalMessages - summarizedUpTo;

        logger.debug("Conversation {}: {} total messages, {} summarized, {} unsummarized",
                conversation.getId(), totalMessages, summarizedUpTo, unsummarizedCount);

        // Se há mais mensagens que o threshold, fazer summarization
        if (totalMessages >= SUMMARIZATION_THRESHOLD) {
            logger.info("Triggering summarization for conversation {}", conversation.getId());
            return performIncrementalSummarization(conversation);
        }

        return false;
    }

    /**
     * Executa summarization incremental.
     * Mantém as últimas SLIDING_WINDOW_SIZE mensagens e resume as antigas.
     * 
     * @param conversation A conversa a resumir
     * @return true se bem-sucedido
     */
    @Transactional
    public boolean performIncrementalSummarization(Conversation conversation) {
        try {
            List<Message> allMessages = messageRepository.findByConversationOrderBySequenceNumberAsc(conversation);
            int totalMessages = allMessages.size();
            Integer summaryUpTo = conversation.getSummaryUpToSequence();
            int summarizedUpTo = summaryUpTo != null ? summaryUpTo : 0;

            // Calcular até onde resumir (deixar SLIDING_WINDOW_SIZE mensagens recentes)
            int summarizeUpTo = totalMessages - SLIDING_WINDOW_SIZE;
            
            if (summarizeUpTo <= summarizedUpTo) {
                logger.debug("No new messages to summarize for conversation {}", conversation.getId());
                return false;
            }

            // Resumir apenas SUMMARIZATION_BATCH mensagens (5 em 5)
            int batchEnd = Math.min(summarizedUpTo + SUMMARIZATION_BATCH, summarizeUpTo);
            
            // Obter mensagens a resumir (batch de 5)
            List<Message> messagesToSummarize = allMessages.subList(summarizedUpTo, batchEnd);
            
            if (messagesToSummarize.isEmpty()) {
                return false;
            }
            
            // Verificar se temos um batch completo de 5 mensagens
            if (messagesToSummarize.size() < SUMMARIZATION_BATCH && summarizeUpTo > batchEnd) {
                logger.debug("Waiting for complete batch of {} messages (current: {})",
                        SUMMARIZATION_BATCH, messagesToSummarize.size());
                return false;
            }

            logger.info("Summarizing {} message(s) for conversation {} (from seq {} to {})",
                    messagesToSummarize.size(), conversation.getId(), summarizedUpTo + 1, batchEnd);

            // Construir contexto para summarization
            StringBuilder messagesToSummarizeText = new StringBuilder();
            for (Message msg : messagesToSummarize) {
                String role = msg.getRole() == MessageRole.USER ? "Utilizador" : "Assistente";
                messagesToSummarizeText.append(role).append(": ").append(msg.getContent()).append("\n\n");
            }

            // Construir prompt para summarization incremental
            String summaryPrompt = buildSummarizationPrompt(
                    conversation.getSummary(),
                    messagesToSummarizeText.toString()
            );

            // Chamar middleware para gerar resumo
            String newSummary = middlewareClient.fetchAiResponse(
                    summaryPrompt
            );

            // Atualizar conversa com novo resumo
            conversation.setSummary(newSummary);
            conversation.setSummaryUpToSequence(batchEnd);
            conversationRepository.save(conversation);

            // Tokens serão registrados pelo middleware no endpoint de summarization
            logger.info("✅ Summarization completed: {} chars, up to sequence {}", 
                    newSummary.length(), summarizeUpTo);

            logger.info("✅ Summarization completed for conversation {}. Summary length: {} chars",
                    conversation.getId(), newSummary.length());

            return true;

        } catch (Exception e) {
            logger.error("❌ Error during summarization for conversation {}: {}",
                    conversation.getId(), e.getMessage(), e);
            return false;
        }
    }

    /**
     * Constrói o prompt para summarization incremental.
     * 
     * @param previousSummary Resumo anterior (null se for o primeiro)
     * @param newMessages Novas mensagens a incluir no resumo
     * @return Prompt formatado
     */
    private String buildSummarizationPrompt(String previousSummary, String newMessages) {
        if (previousSummary == null || previousSummary.isBlank()) {
            // Primeiro resumo
            return String.format("""
                    Por favor, cria um resumo conciso e informativo desta conversa.
                    Foca-te nos tópicos principais discutidos, decisões tomadas e informações importantes.
                    Mantém o resumo objetivo e factual.
                    
                    Conversa:
                    %s
                    
                    Responde APENAS com o resumo, sem introduções ou conclusões.
                    """, newMessages);
        } else {
            // Resumo incremental
            return String.format("""
                    Tens um resumo existente de uma conversa e novas mensagens para incluir.
                    Atualiza o resumo para incluir as novas informações, mantendo o contexto anterior.
                    
                    Resumo anterior:
                    %s
                    
                    Novas mensagens:
                    %s
                    
                    Cria um resumo atualizado que integre ambos de forma coerente.
                    Responde APENAS com o resumo atualizado, sem introduções ou conclusões.
                    """, previousSummary, newMessages);
        }
    }

    /**
     * Obtém o resumo atual de uma conversa (se existir).
     * 
     * @param conversationId ID da conversa
     * @return Resumo ou null se não existir
     */
    public String getSummary(Long conversationId) {
        return conversationRepository.findById(conversationId)
                .map(Conversation::getSummary)
                .orElse(null);
    }

    /**
     * Obtém estatísticas de summarization para uma conversa.
     */
    public SummarizationStats getStats(Long conversationId) {
        Conversation conv = conversationRepository.findById(conversationId).orElse(null);
        if (conv == null) {
            return null;
        }

        long totalMessagesLong = messageRepository.countByConversation(conv);
        int totalMessages = (int) totalMessagesLong;
        Integer summaryUpTo = conv.getSummaryUpToSequence();
        int summarizedCount = summaryUpTo != null ? summaryUpTo : 0;
        int recentCount = totalMessages - summarizedCount;
        boolean hasSummary = conv.getSummary() != null && !conv.getSummary().isBlank();

        return new SummarizationStats(
                hasSummary,
                summarizedCount,
                recentCount,
                totalMessages,
                hasSummary ? conv.getSummary().length() : 0
        );
    }

    /**
     * Record para estatísticas de summarization.
     */
    public record SummarizationStats(
            boolean hasSummary,
            int summarizedMessageCount,
            int recentMessageCount,
            int totalMessageCount,
            int summaryLength
    ) {}
}
