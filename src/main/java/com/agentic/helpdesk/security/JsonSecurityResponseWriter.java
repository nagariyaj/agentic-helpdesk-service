package com.agentic.helpdesk.security;

import tools.jackson.databind.json.JsonMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

import java.io.IOException;

public class JsonSecurityResponseWriter {

    private final JsonMapper jsonMapper;

    public JsonSecurityResponseWriter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public void write(
        HttpServletRequest request,
        HttpServletResponse response,
        int status,
        String error,
        String message
    ) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(
            response.getOutputStream(),
            ErrorResponse.of(status, error, message, request.getRequestURI())
        );
    }
}
