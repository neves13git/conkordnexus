package com.conkord.backend.client.dto;

import java.util.List;
import java.util.Map;

public record MiddlewareRequestDto(
        String message,
        List<Map<String, String>> history
) {
}

