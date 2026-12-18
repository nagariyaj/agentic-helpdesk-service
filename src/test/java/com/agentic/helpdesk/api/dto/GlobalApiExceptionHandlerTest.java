
package com.agentic.helpdesk.api.dto;

import com.agentic.helpdesk.security.ErrorResponse;
import com.agentic.helpdesk.ticket.TicketIdGenerationException;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalApiExceptionHandlerTest {

    private final GlobalApiExceptionHandler handler =
            new GlobalApiExceptionHandler();

    private final HttpServletRequest request =
            mock(HttpServletRequest.class);

    GlobalApiExceptionHandlerTest() {
        when(request.getRequestURI())
                .thenReturn("/api/v1/tickets");
    }

    @Test
    void shouldReturnBadRequestWithFieldErrorsForValidationFailure() {
        BeanPropertyBindingResult bindingResult =
                new BeanPropertyBindingResult(new Object(), "request");

        bindingResult.addError(new FieldError(
                "request",
                "subject",
                "",
                false,
                null,
                null,
                "Subject is required"
        ));

        MethodArgumentNotValidException exception =
                new MethodArgumentNotValidException(null, bindingResult);

        ResponseEntity<ErrorResponse> response =
                handler.handleValidationException(exception, request);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().message())
                .isEqualTo("Request validation failed");
        assertThat(response.getBody().path())
                .isEqualTo("/api/v1/tickets");
        assertThat(response.getBody().fieldErrors())
                .hasSize(1);

        assertThat(response.getBody().fieldErrors().getFirst().field())
                .isEqualTo("subject");

        assertThat(response.getBody().fieldErrors().getFirst().message())
                .isEqualTo("Subject is required");
    }

    @Test
    void shouldReturnBadRequestForMalformedJson() {
        HttpMessageNotReadableException exception =
                new HttpMessageNotReadableException(
                        "Malformed JSON",
                        new org.springframework.mock.http.MockHttpInputMessage(
                                new byte[0]
                        )
                );

        ResponseEntity<ErrorResponse> response =
                handler.handleMalformedJson(exception, request);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().message())
                .isEqualTo("Malformed or invalid JSON request");
        assertThat(response.getBody().fieldErrors()).isEmpty();
    }

    @Test
    void shouldPreserveNotFoundStatus() {
        ResponseStatusException exception =
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ticket not found"
                );

        ResponseEntity<ErrorResponse> response =
                handler.handleResponseStatusException(exception, request);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(404);
        assertThat(response.getBody().message())
                .isEqualTo("Ticket not found");
    }

    @Test
    void shouldPreserveConflictStatus() {
        ResponseStatusException exception =
                new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Internal conflict detail"
                );

        ResponseEntity<ErrorResponse> response =
                handler.handleResponseStatusException(exception, request);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(409);
        assertThat(response.getBody().message())
                .isEqualTo(
                        "Request conflicts with an existing idempotency key"
                );

        assertThat(response.getBody().message())
                .doesNotContain("Internal conflict detail");
    }

    @Test
    void shouldReturnServiceUnavailableForTicketIdGenerationFailure() {
        TicketIdGenerationException exception =
                new TicketIdGenerationException(
                        "Internal sequence detail",
                        new RuntimeException("Database detail")
                );

        ResponseEntity<ErrorResponse> response =
                handler.handleTicketIdGenerationException(exception, request);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(503);
        assertThat(response.getBody().message())
                .isEqualTo(
                        "Ticket ID generation is temporarily unavailable"
                );
    }

    @Test
    void shouldReturnGenericInternalServerError() {
        Exception exception =
                new RuntimeException("Sensitive internal exception");

        ResponseEntity<ErrorResponse> response =
                handler.handleUnexpectedException(exception, request);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(500);
        assertThat(response.getBody().message())
                .isEqualTo("An unexpected error occurred");

        assertThat(response.getBody().message())
                .doesNotContain("Sensitive internal exception");
    }
}
