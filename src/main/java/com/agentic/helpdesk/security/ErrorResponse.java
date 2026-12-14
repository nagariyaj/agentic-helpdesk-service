package com.agentic.helpdesk.security;

import java.time.Instant;
import java.util.List;

public record ErrorResponse(
    Instant timestamp,
    int status,
    String error,
    String message,
    String path,
    List<FieldError> fieldErrors
) {
    public ErrorResponse {
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public static ErrorResponse of(
        int status,
        String error,
        String message,
        String path
    ) {
        return new ErrorResponse(Instant.now(), status, error, message, path, List.of());
    }

    public record FieldError(String field, String message) {
    }
}
