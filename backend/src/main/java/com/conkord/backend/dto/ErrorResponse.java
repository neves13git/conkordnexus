package com.conkord.backend.dto;

import java.time.OffsetDateTime;

public record ErrorResponse(
        String message,
        String error,
        OffsetDateTime timestamp
) {
    public static ErrorResponse of(String message, String error) {
        return new ErrorResponse(message, error, OffsetDateTime.now());
    }
}

