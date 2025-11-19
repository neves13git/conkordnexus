package com.conkord.backend.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.conkord.backend.client.MiddlewareClient;
import com.conkord.backend.client.dto.MiddlewareResponseDto;
import com.conkord.backend.dto.InteractionRequest;
import com.conkord.backend.dto.InteractionResponse;
import com.conkord.backend.exception.MiddlewareException;
import com.conkord.backend.exception.RateLimitExceededException;
import com.conkord.backend.exception.ResourceNotFoundException;
import com.conkord.backend.model.Conversation;
import com.conkord.backend.model.Message;
import com.conkord.backend.model.MessageRole;
import com.conkord.backend.repository.ConversationRepository;
import com.conkord.backend.repository.MessageRepository;

@Service
public class ConversationService {

    private static final Logger logger = LoggerFactory.getLogger(ConversationService.class);
    private static final int PRELIMINARY_TITLE_THRESHOLD = 2; // Gerar título preliminar após 2 mensagens
    private static final int TITLE_GENERATION_THRESHOLD = 6; // Refinar título após 6 mensagens
    private static final int MAX_HISTORY_MESSAGES = 10; // Máximo de mensagens históricas enviadas ao LLM (sliding window)

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final MiddlewareClient middlewareClient;
    private final TokenUsageService tokenUsageService;
    private final RateLimitService rateLimitService;
    private final SummarizationService summarizationService;

    public ConversationService(ConversationRepository conversationRepository,
                               MessageRepository messageRepository,
                               MiddlewareClient middlewareClient,
                               TokenUsageService tokenUsageService,
                               RateLimitService rateLimitService,
                               SummarizationService summarizationService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.middlewareClient = middlewareClient;
        this.tokenUsageService = tokenUsageService;
        this.rateLimitService = rateLimitService;
        this.summarizationService = summarizationService;
    }

    @Transactional
    public InteractionResponse processMessage(InteractionRequest request, String userId) {
        logger.info("Processing message - conversationId: {}, userUUID: {}, message length: {}",
                request.conversationId(), userId, request.message().length());

        // 0. Verificar rate limits ANTES de processar
        RateLimitService.RateLimitResult rateLimitResult = rateLimitService.checkAllLimits(userId);
        if (!rateLimitResult.allowed()) {
            logger.warn("Rate limit exceeded for user: {} - {}", userId, rateLimitResult.reason());
            throw new RateLimitExceededException(
                    rateLimitResult.reason(),
                    rateLimitResult.tokensConsumed(),
                    rateLimitResult.costEur()
            );
        }

        Conversation conversation;
        List<Message> history;

        // 1. Obtem ou cria conversação
        if (request.conversationId() == null) {
            // Nova conversação
            conversation = new Conversation();
            conversation.setUserId(userId);  // Associar ao utilizador através do UUID
            conversation.setTitle("Nova Conversa"); // Título temporário
            conversation.setIsActive(true);
            conversation = conversationRepository.save(conversation);
            history = new ArrayList<>();
            logger.info("Created new conversation with id: {} for user UUID: {}", conversation.getId(), userId);
        } else {
            // Conversação existente
            conversation = conversationRepository.findById(request.conversationId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Conversação não encontrada: " + request.conversationId()));
            
            // Verificar se a conversa pertence ao utilizador
            if (!userId.equals(conversation.getUserId())) {
                throw new ResourceNotFoundException(
                        "Conversação não encontrada ou não tem permissão: " + request.conversationId());
            }
            
            history = messageRepository.findByConversationOrderBySequenceNumberAsc(conversation);
            logger.debug("Found existing conversation with {} messages", history.size());
        }

        // 2. Criar mensagem USER
        int userSequenceNumber = history.size() + 1;
        Message userMessage = new Message();
        userMessage.setConversation(conversation);
        userMessage.setRole(MessageRole.USER);
        userMessage.setContent(request.message());
        userMessage.setSequenceNumber(userSequenceNumber);
        userMessage = messageRepository.save(userMessage);

        // 3. Preparar histórico para o middleware com summarization
        List<Map<String, String>> historyForMiddleware = new ArrayList<>();
        
        Integer summaryUpTo = conversation.getSummaryUpToSequence();
        int summarizedUpTo = summaryUpTo != null ? summaryUpTo : 0;
        
        // 3.1. Adicionar resumo se existir (mensagens antigas resumidas)
        String summary = conversation.getSummary();
        if (summary != null && !summary.isBlank()) {
            Map<String, String> summaryItem = new HashMap<>();
            summaryItem.put("role", "system");
            summaryItem.put("content", "📝 Resumo da conversa anterior: " + summary);
            historyForMiddleware.add(summaryItem);
            logger.debug("Including conversation summary ({} chars) for conversation {}",
                    summary.length(), conversation.getId());
        }
        
        // 3.2. Adicionar mensagens da window de summarization (5 mensagens após o resumo)
        // Estas são as mensagens que estão a ser preparadas para o próximo resumo
        int summarizationWindowStart = summarizedUpTo;
        int summarizationWindowEnd = Math.min(summarizedUpTo + 5, history.size());
        
        if (summarizationWindowEnd > summarizationWindowStart) {
            List<Message> summarizationWindow = history.subList(summarizationWindowStart, summarizationWindowEnd);
            for (Message msg : summarizationWindow) {
                Map<String, String> historyItem = new HashMap<>();
                historyItem.put("role", msg.getRole().name().toLowerCase());
                historyItem.put("content", msg.getContent());
                historyForMiddleware.add(historyItem);
            }
            logger.debug("Including {} messages from summarization window (seq {} to {})",
                    summarizationWindow.size(), summarizationWindowStart + 1, summarizationWindowEnd);
        }
        
        // 3.3. Adicionar sliding window (últimas 10 mensagens completas)
        int slidingWindowStart = Math.max(summarizationWindowEnd, history.size() - MAX_HISTORY_MESSAGES);
        List<Message> recentHistory = history.subList(slidingWindowStart, history.size());
        
        for (Message msg : recentHistory) {
            Map<String, String> historyItem = new HashMap<>();
            historyItem.put("role", msg.getRole().name().toLowerCase());
            historyItem.put("content", msg.getContent());
            historyForMiddleware.add(historyItem);
        }
        
        logger.debug("Sending summary: {}, summarization window: {} msgs, sliding window: {} msgs",
                summary != null, summarizationWindowEnd - summarizationWindowStart, recentHistory.size());

        // 4. Chamar middleware com histórico e obter resposta completa
        try {
            MiddlewareResponseDto middlewareResponse = middlewareClient.fetchAiResponseWithHistoryComplete(
                    request.message(),
                    historyForMiddleware
            );

            // Extrair reasoning se disponível
            String reasoning = middlewareResponse.reasoning();
            String aiMessage = middlewareResponse.aiMessage();

            // 5. Criar mensagem ASSISTANT
            int assistantSequenceNumber = userSequenceNumber + 1;
            Message assistantMessage = new Message();
            assistantMessage.setConversation(conversation);
            assistantMessage.setRole(MessageRole.ASSISTANT);
            assistantMessage.setContent(aiMessage);
            assistantMessage.setReasoning(reasoning);
            assistantMessage.setSequenceNumber(assistantSequenceNumber);
            assistantMessage = messageRepository.save(assistantMessage);

            // 6. Registar consumo de tokens na BD
            tokenUsageService.recordTokenUsage(
                    userId,
                    conversation.getId(),
                    "chat",
                    middlewareResponse.promptTokens(),
                    middlewareResponse.completionTokens(),
                    middlewareResponse.model()
            );

            // 7. Gerar título automaticamente
            int totalMessages = history.size() + 2; // +2 pelas novas mensagens (user + assistant)
            
            if (totalMessages == PRELIMINARY_TITLE_THRESHOLD) {
                // Gerar título preliminar após 2 mensagens
                generateAndSetTitle(conversation, true);
            } else if (totalMessages == TITLE_GENERATION_THRESHOLD) {
                // Refinar título com mais contexto após 6 mensagens
                generateAndSetTitle(conversation, false);
            }

            // 8. Verificar e executar summarization se necessário
            summarizationService.checkAndSummarize(conversation);

            logger.info("Successfully processed message for conversation: {}", conversation.getId());

            // 8. Popular métricas de tokens para resposta
            InteractionResponse.TokenMetrics tokenMetrics = new InteractionResponse.TokenMetrics(
                    middlewareResponse.promptTokens(),
                    middlewareResponse.completionTokens(),
                    middlewareResponse.totalTokens(),
                    null  // costEur será calculado pelo frontend se necessário
            );

            return new InteractionResponse(
                    conversation.getId(),
                    userMessage.getContent(),
                    assistantMessage.getContent(),
                    assistantMessage.getCreatedAt(),
                    tokenMetrics
            );

        } catch (Exception e) {
            logger.error("Error processing message for conversation: {}", conversation.getId(), e);
            throw new MiddlewareException("Erro ao obter resposta da IA", e);
        }
    }

    /**
     * Gera título automaticamente usando o LLM baseado nas mensagens.
     * @param conversation A conversa para gerar o título
     * @param isPreliminary Se true, gera um título preliminar simples; se false, gera título detalhado
     */
    private void generateAndSetTitle(Conversation conversation, boolean isPreliminary) {
        try {
            logger.info("Generating {} title for conversation: {}", 
                    isPreliminary ? "preliminary" : "refined", conversation.getId());
            
            // Procurar mensagens
            List<Message> messages = messageRepository.findByConversationOrderBySequenceNumberAsc(conversation);
            StringBuilder conversationSummary = new StringBuilder();
            
            // Definir quantas mensagens incluir no contexto
            int messagesToInclude = isPreliminary ? 1 : 3;
            int count = 0;
            for (Message msg : messages) {
                if (msg.getRole() == MessageRole.USER && count < messagesToInclude) {
                    conversationSummary.append(msg.getContent()).append("\n");
                    count++;
                }
            }

            // Criar prompt adequado ao tipo de título
            String prompt;
            if (isPreliminary) {
                prompt = "Com base nesta pergunta inicial, crie um título muito curto (máximo 40 caracteres) que capture o tema principal. Responda APENAS com o título, sem aspas ou explicações:\n\n" 
                        + conversationSummary.toString();
            } else {
                prompt = "Com base nestas perguntas, crie um título descritivo (máximo 50 caracteres) que resuma bem o tema da conversa. Responda APENAS com o título, sem aspas ou explicações:\n\n" 
                        + conversationSummary.toString();
            }
            
            String response = middlewareClient.fetchAiResponse(prompt);
            
            // Limpar e validar título
            String generatedTitle = response.trim();
            generatedTitle = generatedTitle.trim().replaceAll("^\"|\"$", "");
            
            // Remover possíveis prefixos que o LLM possa adicionar
            generatedTitle = generatedTitle.replaceAll("^(Título:|Title:)\\s*", "");
            
            // Remover formatação markdown
            generatedTitle = generatedTitle.replaceAll("[*_#]", "");
            
            // Truncar se for muito longo
            if (generatedTitle.length() > 50) {
                generatedTitle = generatedTitle.substring(0, 47) + "...";
            }
            
            // Validar que não está vazio
            if (generatedTitle.isEmpty() || generatedTitle.isBlank()) {
                generatedTitle = "Conversa " + conversation.getId();
            }
            
            conversation.setTitle(generatedTitle);
            conversationRepository.save(conversation);
            
            logger.info("Generated title for conversation {}: {}", conversation.getId(), generatedTitle);
            
        } catch (Exception e) {
            logger.warn("Failed to generate title for conversation: {}. Using default.", conversation.getId(), e);
            conversation.setTitle("Conversa " + conversation.getId());
            conversationRepository.save(conversation);
        }
    }

    /**
     * Lista todas as conversações ativas de um utilizador.
     */
    public List<Conversation> listActiveConversations(String userId) {
        return conversationRepository.findByUserIdAndIsActiveTrueOrderByUpdatedAtDesc(userId);
    }
    
    /**
     * Obtém contagem de mensagens para uma conversa.
     */
    public long getMessageCount(Conversation conversation) {
        return messageRepository.countByConversation(conversation);
    }

    /**
     * Obtém uma conversação completa com todas as mensagens (com verificação de permissão).
     */
    public Conversation getConversation(Long conversationId, String userId) {
        logger.info("Getting conversation {} for user {}", conversationId, userId);
        
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversação não encontrada: " + conversationId));
        
        logger.debug("Found conversation {} with userId: {}", conversationId, conversation.getUserId());
        
        // Verificar se a conversa pertence ao utilizador
        if (!userId.equals(conversation.getUserId())) {
            logger.warn("User {} tried to access conversation {} owned by {}", userId, conversationId, conversation.getUserId());
            throw new ResourceNotFoundException(
                    "Conversação não encontrada ou não tem permissão: " + conversationId);
        }
        
        // Carregar mensagens (já ordenadas pela query do repository)
        logger.debug("Loading messages for conversation {}", conversationId);
        List<Message> messages = messageRepository.findByConversationOrderBySequenceNumberAsc(conversation);
        logger.info("Loaded {} messages for conversation {}", messages.size(), conversationId);
        conversation.setMessages(messages);
        
        return conversation;
    }

    /**
     * Deleta uma conversação (soft delete) com verificação de permissão.
     */
    @Transactional
    public void deleteConversation(Long conversationId, String userId) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversação não encontrada: " + conversationId));
        
        // Verificar se a conversa pertence ao utilizador
        if (!userId.equals(conversation.getUserId())) {
            throw new ResourceNotFoundException(
                    "Conversação não encontrada ou não tem permissão: " + conversationId);
        }
        
        conversation.setIsActive(false);
        conversationRepository.save(conversation);
        
        logger.info("Conversation {} marked as inactive by user {}", conversationId, userId);
    }

    /**
     * Atualiza o título de uma conversação com verificação de permissão.
     */
    @Transactional
    public Conversation updateTitle(Long conversationId, String newTitle, String userId) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversação não encontrada: " + conversationId));
        
        // Verificar se a conversa pertence ao utilizador
        if (!userId.equals(conversation.getUserId())) {
            throw new ResourceNotFoundException(
                    "Conversação não encontrada ou não tem permissão: " + conversationId);
        }
        
        conversation.setTitle(newTitle);
        return conversationRepository.save(conversation);
    }
}
