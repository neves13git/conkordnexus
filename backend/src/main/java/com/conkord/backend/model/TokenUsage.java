package com.conkord.backend.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Entidade para rastrear consumo de tokens LLM.
 * Permite monitorização de custos e patterns de usage.
 */
@Entity
@Table(name = "token_usage")
public class TokenUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_uuid", nullable = false, length = 36)
    private String userUuid;

    @Column(name = "conversation_id")
    private Long conversationId;

    @Column(name = "endpoint", nullable = false, length = 50)
    private String endpoint;  // 'chat', 'title_generation', 'summarization'

    @Column(name = "prompt_tokens", nullable = false)
    private Integer promptTokens = 0;

    @Column(name = "completion_tokens", nullable = false)
    private Integer completionTokens = 0;

    @Column(name = "total_tokens", nullable = false)
    private Integer totalTokens = 0;

    @Column(name = "model", nullable = false, length = 50)
    private String model;  // 'gpt-4-turbo', 'gpt-4.1-nano', etc

    @Column(name = "cost_eur", precision = 10, scale = 6)
    private BigDecimal costEur = BigDecimal.ZERO;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Construtores
    public TokenUsage() {
    }

    public TokenUsage(String userUuid, Long conversationId, String endpoint, 
                     Integer promptTokens, Integer completionTokens, String model) {
        this.userUuid = userUuid;
        this.conversationId = conversationId;
        this.endpoint = endpoint;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.totalTokens = promptTokens + completionTokens;
        this.model = model;
        this.costEur = calculateCost(promptTokens, completionTokens, model);
    }

    // Getters e Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserUuid() {
        return userUuid;
    }

    public void setUserUuid(String userUuid) {
        this.userUuid = userUuid;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = conversationId;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public Integer getPromptTokens() {
        return promptTokens;
    }

    public void setPromptTokens(Integer promptTokens) {
        this.promptTokens = promptTokens;
        this.totalTokens = promptTokens + this.completionTokens;
    }

    public Integer getCompletionTokens() {
        return completionTokens;
    }

    public void setCompletionTokens(Integer completionTokens) {
        this.completionTokens = completionTokens;
        this.totalTokens = this.promptTokens + completionTokens;
    }

    public Integer getTotalTokens() {
        return totalTokens;
    }

    public void setTotalTokens(Integer totalTokens) {
        this.totalTokens = totalTokens;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public BigDecimal getCostEur() {
        return costEur;
    }

    public void setCostEur(BigDecimal costEur) {
        this.costEur = costEur;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * Calcula o custo estimado baseado no pricing da OpenAI.
     * Preços por 1M tokens em EUR (Novembro 2024, conversão 1 USD = 0.95 EUR):
     * 
     * GPT-4 Turbo:
     * - Input: €9.50 / 1M tokens
     * - Output: €28.50 / 1M tokens
     * 
     * GPT-4o:
     * - Input: €2.38 / 1M tokens
     * - Output: €9.50 / 1M tokens
     * 
     * GPT-4o-mini:
     * - Input: €0.143 / 1M tokens
     * - Output: €0.570 / 1M tokens
     */
    private BigDecimal calculateCost(Integer promptTokens, Integer completionTokens, String model) {
        double inputCostPer1M;
        double outputCostPer1M;

        // Determinar pricing baseado no modelo (valores em EUR)
        if (model.contains("gpt-4-turbo") || model.contains("gpt-4.1")) {
            inputCostPer1M = 9.50;
            outputCostPer1M = 28.50;
        } else if (model.contains("gpt-4o-mini") || model.contains("gpt-4.1-nano")) {
            inputCostPer1M = 0.143;
            outputCostPer1M = 0.570;
        } else if (model.contains("gpt-4o")) {
            inputCostPer1M = 2.38;
            outputCostPer1M = 9.50;
        } else {
            // Default para GPT-4 Turbo pricing
            inputCostPer1M = 9.50;
            outputCostPer1M = 28.50;
        }

        // Calcular custo
        double inputCost = (promptTokens / 1_000_000.0) * inputCostPer1M;
        double outputCost = (completionTokens / 1_000_000.0) * outputCostPer1M;
        
        return BigDecimal.valueOf(inputCost + outputCost);
    }

    @Override
    public String toString() {
        return "TokenUsage{" +
                "id=" + id +
                ", userUuid='" + userUuid + '\'' +
                ", conversationId=" + conversationId +
                ", endpoint='" + endpoint + '\'' +
                ", promptTokens=" + promptTokens +
                ", completionTokens=" + completionTokens +
                ", totalTokens=" + totalTokens +
                ", model='" + model + '\'' +
                ", costEur=" + costEur +
                ", createdAt=" + createdAt +
                '}';
    }
}
