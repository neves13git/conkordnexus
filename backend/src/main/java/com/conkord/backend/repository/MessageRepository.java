package com.conkord.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.conkord.backend.model.Conversation;
import com.conkord.backend.model.Message;

public interface MessageRepository extends JpaRepository<Message, Long> {
    
    /**
     * Busca todas as mensagens de uma conversação ordenadas por número de sequência.
     */
    List<Message> findByConversationOrderBySequenceNumberAsc(Conversation conversation);
    
    /**
     * Conta o número de mensagens numa conversação.
     */
    long countByConversation(Conversation conversation);
}