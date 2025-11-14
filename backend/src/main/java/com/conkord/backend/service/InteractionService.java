package com.conkord.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.conkord.backend.client.MiddlewareClient;
import com.conkord.backend.dto.InteractionRequest;
import com.conkord.backend.dto.InteractionResponse;
import com.conkord.backend.exception.MiddlewareException;
import com.conkord.backend.model.Interaction;
import com.conkord.backend.repository.InteractionRepository;

import jakarta.transaction.Transactional;

@Service
public class InteractionService {

    private static final Logger logger = LoggerFactory.getLogger(InteractionService.class);

    private final InteractionRepository interactionRepository;
    private final MiddlewareClient middlewareClient;

    public InteractionService(InteractionRepository interactionRepository,
                              MiddlewareClient middlewareClient) {
        this.interactionRepository = interactionRepository;
        this.middlewareClient = middlewareClient;
    }

    @Transactional
    public InteractionResponse processInteraction(InteractionRequest request) {
        logger.info("Processing interaction request - chatId: {}, message length: {}",
                request.chatId(), request.message().length());

        // Sempre criar uma nova interaction (incremental)
        Interaction interaction = new Interaction();
        interaction.setUserInput(request.message());

        Interaction savedInteraction = interactionRepository.save(interaction);
        logger.debug("Created new interaction with chatId: {}", savedInteraction.getChatId());

        try {
            String aiResponse = middlewareClient.fetchAiResponse(
                    savedInteraction.getChatId(), request.message());
            savedInteraction.setAiOutput(aiResponse);

            Interaction completedInteraction = interactionRepository.save(savedInteraction);
            logger.info("Completed interaction - chatId: {}", completedInteraction.getChatId());

            return new InteractionResponse(
                    completedInteraction.getChatId(),
                    completedInteraction.getUserInput(),
                    completedInteraction.getAiOutput(),
                    completedInteraction.getCreatedAt()
            );
        } catch (Exception e) {
            logger.error("Error processing interaction for chatId: {}", savedInteraction.getChatId(), e);
            throw new MiddlewareException("Erro ao obter resposta da IA", e);
        }
    }
}

