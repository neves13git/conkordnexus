package com.conkord.backend.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.conkord.backend.model.TokenUsage;

/**
 * Repository para operações de Token Usage tracking.
 */
@Repository
public interface TokenUsageRepository extends JpaRepository<TokenUsage, Long> {

    /**
     * Buscar todo o consumo de um utilizador.
     */
    List<TokenUsage> findByUserUuid(String userUuid);

    /**
     * Buscar consumo de uma conversa específica.
     */
    List<TokenUsage> findByConversationId(Long conversationId);

    /**
     * Buscar consumo por endpoint.
     */
    List<TokenUsage> findByEndpoint(String endpoint);

    /**
     * Buscar consumo de um utilizador num período.
     */
    List<TokenUsage> findByUserUuidAndCreatedAtBetween(
            String userUuid, 
            LocalDateTime start, 
            LocalDateTime end
    );

    /**
     * Calcular total de tokens de um utilizador no último mês.
     */
    @Query("SELECT COALESCE(SUM(t.totalTokens), 0) FROM TokenUsage t " +
           "WHERE t.userUuid = :userUuid " +
           "AND t.createdAt >= :startDate")
    Long sumTokensByUserSince(@Param("userUuid") String userUuid, 
                              @Param("startDate") LocalDateTime startDate);

    /**
     * Calcular custo total de um utilizador no último mês.
     */
    @Query("SELECT COALESCE(SUM(t.costEur), 0) FROM TokenUsage t " +
           "WHERE t.userUuid = :userUuid " +
           "AND t.createdAt >= :startDate")
    Double sumCostByUserSince(@Param("userUuid") String userUuid, 
                              @Param("startDate") LocalDateTime startDate);

    /**
     * Estatísticas de consumo por utilizador.
     */
    @Query("SELECT t.userUuid, COUNT(t), SUM(t.totalTokens), SUM(t.costEur) " +
           "FROM TokenUsage t " +
           "WHERE t.createdAt >= :startDate " +
           "GROUP BY t.userUuid " +
           "ORDER BY SUM(t.totalTokens) DESC")
    List<Object[]> getTopConsumersSince(@Param("startDate") LocalDateTime startDate);

    /**
     * Estatísticas de consumo por endpoint.
     */
    @Query("SELECT t.endpoint, COUNT(t), AVG(t.totalTokens), SUM(t.totalTokens) " +
           "FROM TokenUsage t " +
           "WHERE t.createdAt >= :startDate " +
           "GROUP BY t.endpoint")
    List<Object[]> getEndpointStatsSince(@Param("startDate") LocalDateTime startDate);

    /**
     * Consumo diário agregado (últimos N dias).
     */
    @Query(value = "SELECT DATE(created_at) as day, " +
                   "COUNT(*) as requests, " +
                   "SUM(total_tokens) as tokens, " +
                   "SUM(cost_eur) as cost " +
                   "FROM token_usage " +
                   "WHERE created_at >= :startDate " +
                   "GROUP BY DATE(created_at) " +
                   "ORDER BY day DESC", 
           nativeQuery = true)
    List<Object[]> getDailyUsageSince(@Param("startDate") LocalDateTime startDate);

    /**
     * Buscar todos os registros após uma data específica.
     */
    List<TokenUsage> findByCreatedAtAfter(LocalDateTime startDate);
}
