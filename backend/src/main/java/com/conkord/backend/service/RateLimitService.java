package com.conkord.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Service para gestão de Rate Limiting baseado em consumo de tokens.
 * Previne abuso e controla custos limitando consumo mensal/diário por utilizador.
 */
@Service
public class RateLimitService {

    private static final Logger logger = LoggerFactory.getLogger(RateLimitService.class);

    // Limites padrão (podem ser configurados por perfil de utilizador)
    private static final Long DEFAULT_MONTHLY_TOKEN_LIMIT = 1_000_000L; // 1M tokens/mês
    private static final Long DEFAULT_DAILY_TOKEN_LIMIT = 50_000L; // 50k tokens/dia
    private static final Double DEFAULT_MONTHLY_COST_LIMIT_EUR = 10.0; // €10/mês

    private final TokenUsageService tokenUsageService;

    public RateLimitService(TokenUsageService tokenUsageService) {
        this.tokenUsageService = tokenUsageService;
    }

    /**
     * Verifica se utilizador pode fazer nova requisição baseado em limites mensais.
     *
     * @param userUuid UUID do utilizador
     * @return RateLimitResult com informação se pode proceder
     */
    public RateLimitResult checkMonthlyLimit(String userUuid) {
        Long monthlyTokens = tokenUsageService.getMonthlyTokens(userUuid);
        Double monthlyCost = tokenUsageService.getMonthlyCost(userUuid);

        boolean tokenLimitExceeded = monthlyTokens >= DEFAULT_MONTHLY_TOKEN_LIMIT;
        boolean costLimitExceeded = monthlyCost >= DEFAULT_MONTHLY_COST_LIMIT_EUR;

        if (tokenLimitExceeded || costLimitExceeded) {
            logger.warn("Monthly limit exceeded for user: {} - tokens: {}/{}, cost: €{}/€{}", 
                    userUuid, monthlyTokens, DEFAULT_MONTHLY_TOKEN_LIMIT, 
                    monthlyCost, DEFAULT_MONTHLY_COST_LIMIT_EUR);

            String reason = tokenLimitExceeded 
                    ? String.format("Limite mensal de tokens excedido (%d/%d)", monthlyTokens, DEFAULT_MONTHLY_TOKEN_LIMIT)
                    : String.format("Limite mensal de custo excedido (€%.2f/€%.2f)", monthlyCost, DEFAULT_MONTHLY_COST_LIMIT_EUR);

            return new RateLimitResult(false, reason, monthlyTokens, monthlyCost);
        }

        return new RateLimitResult(true, null, monthlyTokens, monthlyCost);
    }

    /**
     * Verifica se utilizador pode fazer nova requisição baseado em limites diários.
     *
     * @param userUuid UUID do utilizador
     * @return RateLimitResult com informação se pode proceder
     */
    public RateLimitResult checkDailyLimit(String userUuid) {
        Long dailyTokens = tokenUsageService.getDailyTokens(userUuid);

        if (dailyTokens >= DEFAULT_DAILY_TOKEN_LIMIT) {
            logger.warn("Daily limit exceeded for user: {} - tokens: {}/{}", 
                    userUuid, dailyTokens, DEFAULT_DAILY_TOKEN_LIMIT);

            String reason = String.format("Limite diário de tokens excedido (%d/%d)", 
                    dailyTokens, DEFAULT_DAILY_TOKEN_LIMIT);

            return new RateLimitResult(false, reason, dailyTokens, 0.0);
        }

        return new RateLimitResult(true, null, dailyTokens, 0.0);
    }

    /**
     * Verifica todos os limites (mensal e diário).
     *
     * @param userUuid UUID do utilizador
     * @return RateLimitResult agregado
     */
    public RateLimitResult checkAllLimits(String userUuid) {
        // Verificar limite mensal primeiro (mais crítico)
        RateLimitResult monthlyResult = checkMonthlyLimit(userUuid);
        if (!monthlyResult.allowed()) {
            return monthlyResult;
        }

        // Verificar limite diário
        RateLimitResult dailyResult = checkDailyLimit(userUuid);
        if (!dailyResult.allowed()) {
            return dailyResult;
        }

        // Ambos OK - retornar resultado mensal (tem mais info)
        return monthlyResult;
    }

    /**
     * Obter estatísticas de consumo do utilizador.
     *
     * @param userUuid UUID do utilizador
     * @return UsageStats com informação detalhada
     */
    public UsageStats getUserUsageStats(String userUuid) {
        Long monthlyTokens = tokenUsageService.getMonthlyTokens(userUuid);
        Double monthlyCost = tokenUsageService.getMonthlyCost(userUuid);
        Long dailyTokens = tokenUsageService.getDailyTokens(userUuid);
        Double dailyCost = tokenUsageService.getDailyCost(userUuid);

        double monthlyTokensPercentage = (monthlyTokens * 100.0) / DEFAULT_MONTHLY_TOKEN_LIMIT;
        double monthlyCostPercentage = (monthlyCost * 100.0) / DEFAULT_MONTHLY_COST_LIMIT_EUR;
        double dailyTokensPercentage = (dailyTokens * 100.0) / DEFAULT_DAILY_TOKEN_LIMIT;

        return new UsageStats(
                monthlyTokens, DEFAULT_MONTHLY_TOKEN_LIMIT, monthlyTokensPercentage,
                monthlyCost, DEFAULT_MONTHLY_COST_LIMIT_EUR, monthlyCostPercentage,
                dailyTokens, DEFAULT_DAILY_TOKEN_LIMIT, dailyTokensPercentage,
                dailyCost
        );
    }

    /**
     * Resultado da verificação de rate limit.
     */
    public record RateLimitResult(
            boolean allowed,
            String reason,
            Long tokensConsumed,
            Double costEur
    ) {}

    /**
     * Estatísticas de uso do utilizador.
     */
    public record UsageStats(
            Long monthlyTokens,
            Long monthlyTokenLimit,
            double monthlyTokensPercentage,
            Double monthlyCostEur,
            Double monthlyCostLimit,
            double monthlyCostPercentage,
            Long dailyTokens,
            Long dailyTokenLimit,
            double dailyTokensPercentage,
            Double dailyCostEur
    ) {}
}
