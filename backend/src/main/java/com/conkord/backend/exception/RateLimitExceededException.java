package com.conkord.backend.exception;

/**
 * Exceção lançada quando um utilizador excede os limites de rate limiting.
 */
public class RateLimitExceededException extends RuntimeException {
    
    private final Long tokensConsumed;
    private final Double costEur;
    
    public RateLimitExceededException(String message, Long tokensConsumed, Double costEur) {
        super(message);
        this.tokensConsumed = tokensConsumed;
        this.costEur = costEur;
    }
    
    public Long getTokensConsumed() {
        return tokensConsumed;
    }
    
    public Double getCostEur() {
        return costEur;
    }
}
