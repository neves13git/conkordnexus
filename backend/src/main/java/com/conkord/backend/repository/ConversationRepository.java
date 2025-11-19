package com.conkord.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.conkord.backend.model.Conversation;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    
    /**
     * Busca todas as conversações ativas de um utilizador ordenadas por data de atualização.
     */
    List<Conversation> findByUserIdAndIsActiveTrueOrderByUpdatedAtDesc(String userId);
    
    /**
     * Busca todas as conversações ativas ordenadas por data de atualização (mais recentes primeiro).
     * @deprecated Usar findByUserIdAndIsActiveTrueOrderByUpdatedAtDesc para filtrar por utilizador
     */
    @Deprecated
    List<Conversation> findByIsActiveTrueOrderByUpdatedAtDesc();
    
    /**
     * Busca conversações ativas de um utilizador.
     */
    @Query("SELECT c FROM Conversation c WHERE c.userId = :userId AND c.isActive = true ORDER BY c.updatedAt DESC")
    List<Conversation> findActiveConversationsByUser(@Param("userId") String userId);
    
    /**
     * Conta conversações com sumário criado.
     */
    @Query("SELECT COUNT(c) FROM Conversation c WHERE c.summary IS NOT NULL AND LENGTH(c.summary) > 0")
    long countBySummaryIsNotNull();
    
    /**
     * Conta o número de mensagens numa conversação.
     */
    @Query("SELECT COUNT(m) FROM Message m WHERE m.conversation.id = :conversationId")
    long countMessagesByConversation(@Param("conversationId") Long conversationId);
}
