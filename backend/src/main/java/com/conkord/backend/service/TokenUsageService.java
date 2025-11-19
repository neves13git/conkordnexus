package com.conkord.backend.service;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.conkord.backend.model.TokenUsage;
import com.conkord.backend.repository.TokenUsageRepository;

/**
 * Service para gestão de Token Usage tracking.
 */
@Service
public class TokenUsageService {

    private static final Logger logger = LoggerFactory.getLogger(TokenUsageService.class);

    private final TokenUsageRepository tokenUsageRepository;

    public TokenUsageService(TokenUsageRepository tokenUsageRepository) {
        this.tokenUsageRepository = tokenUsageRepository;
    }

    /**
     * Registar consumo de tokens de uma operação.
     * 
     * @param userUuid UUID do utilizador
     * @param conversationId ID da conversa (pode ser null)
     * @param endpoint Tipo de operação ('chat', 'title_generation', etc)
     * @param promptTokens Tokens do prompt (input)
     * @param completionTokens Tokens da completion (output)
     * @param model Nome do modelo usado
     * @return TokenUsage guardado
     */
    @Transactional
    public TokenUsage recordTokenUsage(String userUuid, Long conversationId, String endpoint,
                                      Integer promptTokens, Integer completionTokens, String model) {
        
        TokenUsage usage = new TokenUsage(userUuid, conversationId, endpoint, 
                                         promptTokens, completionTokens, model);
        
        usage = tokenUsageRepository.save(usage);
        
        logger.info("Recorded token usage: user={}, conversation={}, endpoint={}, " +
                   "prompt_tokens={}, completion_tokens={}, total={}, cost=€{}", 
                   userUuid, conversationId, endpoint, 
                   promptTokens, completionTokens, usage.getTotalTokens(), 
                   usage.getCostEur());
        
        return usage;
    }

    /**
     * Obter total de tokens consumidos por um utilizador no último mês.
     */
    public Long getMonthlyTokens(String userUuid) {
        LocalDateTime startOfMonth = LocalDateTime.now().minusMonths(1);
        return tokenUsageRepository.sumTokensByUserSince(userUuid, startOfMonth);
    }

    /**
     * Obter custo total de um utilizador no último mês.
     */
    public Double getMonthlyCost(String userUuid) {
        LocalDateTime startOfMonth = LocalDateTime.now().minusMonths(1);
        return tokenUsageRepository.sumCostByUserSince(userUuid, startOfMonth);
    }

    /**
     * Obter total de tokens consumidos por um utilizador no último dia.
     */
    public Long getDailyTokens(String userUuid) {
        LocalDateTime startOfDay = LocalDateTime.now().toLocalDate().atStartOfDay();
        return tokenUsageRepository.sumTokensByUserSince(userUuid, startOfDay);
    }

    /**
     * Obter custo total de um utilizador no último dia.
     */
    public Double getDailyCost(String userUuid) {
        LocalDateTime startOfDay = LocalDateTime.now().toLocalDate().atStartOfDay();
        return tokenUsageRepository.sumCostByUserSince(userUuid, startOfDay);
    }

    /**
     * Verificar se utilizador atingiu limite mensal de tokens.
     * 
     * @param userUuid UUID do utilizador
     * @param monthlyLimit Limite mensal (ex: 100000 tokens)
     * @return true se atingiu o limite
     */
    public boolean hasReachedMonthlyLimit(String userUuid, Long monthlyLimit) {
        Long consumed = getMonthlyTokens(userUuid);
        return consumed >= monthlyLimit;
    }
}
