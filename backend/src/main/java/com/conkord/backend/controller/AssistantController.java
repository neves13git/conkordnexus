package com.conkord.backend.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.conkord.backend.dto.InteractionRequest;
import com.conkord.backend.dto.InteractionResponse;
import com.conkord.backend.service.InteractionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/assistant")
public class AssistantController {

    private static final Logger logger = LoggerFactory.getLogger(AssistantController.class);

    private final InteractionService interactionService;

    public AssistantController(InteractionService interactionService) {
        this.interactionService = interactionService;
    }

    @PostMapping("/query")
    public ResponseEntity<InteractionResponse> queryAssistant(
            @Valid @RequestBody InteractionRequest request) {
        logger.info("Received query request - chatId: {}, message preview: {}",
                request.chatId(), request.message().substring(0, Math.min(50, request.message().length())));
        
        InteractionResponse response = interactionService.processInteraction(request);
        
        logger.debug("Query processed successfully - chatId: {}", response.chatId());
        return ResponseEntity.ok(response);
    }
}

