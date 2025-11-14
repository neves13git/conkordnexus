package com.conkord.backend.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.conkord.backend.client.dto.MiddlewareRequestDto;
import com.conkord.backend.client.dto.MiddlewareResponseDto;
import com.conkord.backend.exception.MiddlewareException;

@Component
public class MiddlewareClient {

    private static final Logger logger = LoggerFactory.getLogger(MiddlewareClient.class);

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public MiddlewareClient(@Value("${middleware.base-url}") String baseUrl) {
        this.restTemplate = new RestTemplate();
        this.baseUrl = baseUrl;
        logger.info("MiddlewareClient initialized with base URL: {}", baseUrl);
    }

    /**
     * Chama o middleware Python para obter resposta da IA.
     *
     * @param chatId ID do chat (pode ser null para nova conversa)
     * @param message Mensagem do utilizador
     * @return Resposta da IA gerada pelo middleware
     * @throws MiddlewareException se a chamada falhar
     */
    public String fetchAiResponse(Long chatId, String message) {
        String url = baseUrl + "/respond";
        logger.debug("Calling middleware - URL: {}, chatId: {}, message length: {}", url, chatId, message.length());

        MiddlewareRequestDto request = new MiddlewareRequestDto(chatId, message);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<MiddlewareRequestDto> entity = new HttpEntity<>(request, headers);

        try {
            ResponseEntity<MiddlewareResponseDto> response = restTemplate.postForEntity(
                    url, entity, MiddlewareResponseDto.class);

            MiddlewareResponseDto body = response.getBody();
            if (response.getStatusCode().is2xxSuccessful() && body != null) {
                logger.debug("Middleware response received - chatId: {}, response length: {}",
                        body.chatId(), body.aiMessage().length());
                return body.aiMessage();
            } else {
                var status = response.getStatusCode();
                logger.error("Middleware returned invalid response - Status: {}, Body: {}", status, body);
                throw new MiddlewareException("Middleware retornou resposta inválida (Status: " + status + ")");
            }
        } catch (RestClientException e) {
            logger.error("Error communicating with middleware at {}: {}", url, e.getMessage(), e);
            throw new MiddlewareException("Erro ao comunicar com o middleware: " + e.getMessage(), e);
        }
    }
}

