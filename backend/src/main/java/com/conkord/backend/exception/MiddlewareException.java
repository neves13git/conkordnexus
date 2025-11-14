package com.conkord.backend.exception;

public class MiddlewareException extends RuntimeException {
    public MiddlewareException(String message) {
        super(message);
    }

    public MiddlewareException(String message, Throwable cause) {
        super(message, cause);
    }
}

