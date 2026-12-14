package com.agentic.helpdesk.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

public class JsonAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final JsonSecurityResponseWriter responseWriter;

    public JsonAuthenticationEntryPoint(JsonSecurityResponseWriter responseWriter) {
        this.responseWriter = responseWriter;
    }

    @Override
    public void commence(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException authException
    ) throws IOException, ServletException {
        response.setHeader("WWW-Authenticate", "Basic realm=\"helpdesk-service\"");
        responseWriter.write(request, response, 401, "Unauthorized", "Authentication is required");
    }
}
