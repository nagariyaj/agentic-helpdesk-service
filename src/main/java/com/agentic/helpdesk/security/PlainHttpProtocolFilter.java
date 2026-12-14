package com.agentic.helpdesk.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Enumeration;
import java.util.List;

public class PlainHttpProtocolFilter extends OncePerRequestFilter {

    private static final String FORWARDED_PROTO_HEADER = "X-Forwarded-Proto";
    private static final String FORWARDED_HEADER = "Forwarded";

    private final List<IpAddressMatcher> trustedProxies;
    private final JsonSecurityResponseWriter responseWriter;

    public PlainHttpProtocolFilter(
        TrustedProxyProperties trustedProxyProperties,
        JsonSecurityResponseWriter responseWriter
    ) {
        this.trustedProxies = trustedProxyProperties.getTrustedProxies().stream()
            .map(IpAddressMatcher::new)
            .toList();
        this.responseWriter = responseWriter;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String forwardedProto = request.getHeader(FORWARDED_PROTO_HEADER);
        if (request.getHeader(FORWARDED_HEADER) != null) {
            writeBadRequest(request, response, "Conflicting forwarded protocol");
            return;
        }

        if (forwardedProto == null) {
            if (request.isSecure()) {
                filterChain.doFilter(request, response);
            } else {
                writeUpgradeRequired(request, response);
            }
            return;
        }

        if (!isTrustedProxy(request.getRemoteAddr())) {
            writeBadRequest(request, response, "Forwarded protocol is not trusted");
            return;
        }

        Enumeration<String> headers = request.getHeaders(FORWARDED_PROTO_HEADER);
        if (headers == null || !hasExactlyOneValue(headers, forwardedProto)) {
            writeBadRequest(request, response, "Invalid forwarded protocol");
            return;
        }

        if ("https".equalsIgnoreCase(forwardedProto)) {
            filterChain.doFilter(request, response);
        } else if ("http".equalsIgnoreCase(forwardedProto)) {
            if (request.isSecure()) {
                writeBadRequest(request, response, "Conflicting transport protocol");
            } else {
                writeUpgradeRequired(request, response);
            }
        } else {
            writeBadRequest(request, response, "Invalid forwarded protocol");
        }
    }

    private static boolean hasExactlyOneValue(Enumeration<String> headers, String headerValue) {
        if (!headers.hasMoreElements()) {
            return false;
        }
        String onlyValue = headers.nextElement();
        return !headers.hasMoreElements() && headerValue.equals(onlyValue);
    }

    private boolean isTrustedProxy(String remoteAddress) {
        return trustedProxies.stream().anyMatch(matcher -> matcher.matches(remoteAddress));
    }

    private void writeUpgradeRequired(
        HttpServletRequest request,
        HttpServletResponse response
    ) throws IOException {
        response.setHeader("Upgrade", "TLS/1.2");
        responseWriter.write(
            request,
            response,
            HttpStatus.UPGRADE_REQUIRED.value(),
            "Upgrade Required",
            "HTTPS is required"
        );
    }

    private void writeBadRequest(
        HttpServletRequest request,
        HttpServletResponse response,
        String message
    ) throws IOException {
        responseWriter.write(
            request,
            response,
            HttpStatus.BAD_REQUEST.value(),
            "Bad Request",
            message
        );
    }
}
