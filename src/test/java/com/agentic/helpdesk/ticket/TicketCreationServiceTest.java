
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.CreateTicketRequest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class TicketCreationServiceTest {

    private TicketCreationTransactionService transactionService;
    private IdempotencyConflictRecoveryService recoveryService;
    private TicketCreationService service;

    @BeforeEach
    void setUp() {
        transactionService =
                mock(TicketCreationTransactionService.class);
        recoveryService =
                mock(IdempotencyConflictRecoveryService.class);

        service = new TicketCreationService(
                transactionService,
                recoveryService
        );

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "employee1",
                        "password",
                        List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))
                )
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldReturnNormalCreationResult() {
        UUID key = UUID.randomUUID();
        CreateTicketRequest request = validRequest();

        TicketCreationResult expected = mock(TicketCreationResult.class);

        when(transactionService.create(request, key))
                .thenReturn(expected);

        TicketCreationResult result = service.create(request, key);

        assertThat(result).isSameAs(expected);

        verify(transactionService).create(request, key);
        verifyNoInteractions(recoveryService);
    }

    @Test
    void shouldAllowSupportEngineerToCreateTicket() {
        UUID key = UUID.randomUUID();
        CreateTicketRequest request = validRequest();
        TicketCreationResult expected = mock(TicketCreationResult.class);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "support1",
                        "password",
                        List.of(new SimpleGrantedAuthority("ROLE_SUPPORT_ENGINEER"))
                )
        );
        when(transactionService.create(request, key)).thenReturn(expected);

        assertThat(service.create(request, key)).isSameAs(expected);

        verify(transactionService).create(request, key);
        verifyNoInteractions(recoveryService);
    }

    @Test
    void shouldRejectDirectCreationByUnsupportedRole() {
        UUID key = UUID.randomUUID();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin1",
                        "password",
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                )
        );

        assertThatThrownBy(() -> service.create(validRequest(), key))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(transactionService, recoveryService);
    }

    @Test
    void shouldRecoverWhenDatabaseConflictOccurs() {
        UUID key = UUID.randomUUID();
        CreateTicketRequest request = validRequest();

        TicketCreationResult expected = mock(TicketCreationResult.class);

        when(transactionService.create(request, key))
                .thenThrow(new DataIntegrityViolationException(
                        "Duplicate idempotency key"
                ));

        when(recoveryService.recover(
                eq(key),
                eq("employee1"),
                anyString()
        )).thenReturn(Optional.of(expected));

        TicketCreationResult result = service.create(request, key);

        assertThat(result).isSameAs(expected);

        verify(transactionService).create(request, key);
        verify(recoveryService).recover(
                eq(key),
                eq("employee1"),
                anyString()
        );
    }

    @Test
    void shouldRethrowOriginalExceptionWhenRecoveryFindsNoRecord() {
        UUID key = UUID.randomUUID();
        CreateTicketRequest request = validRequest();

        DataIntegrityViolationException originalException =
                new DataIntegrityViolationException("Database constraint failure");

        when(transactionService.create(request, key))
                .thenThrow(originalException);

        when(recoveryService.recover(
                eq(key),
                eq("employee1"),
                anyString()
        )).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request, key))
                .isSameAs(originalException);

        verify(recoveryService).recover(
                eq(key),
                eq("employee1"),
                anyString()
        );
    }

    @Test
    void shouldPropagateConflictReturnedByRecovery() {
        UUID key = UUID.randomUUID();
        CreateTicketRequest request = validRequest();

        when(transactionService.create(request, key))
                .thenThrow(new DataIntegrityViolationException(
                        "Duplicate idempotency key"
                ));

        ResponseStatusException conflict =
                new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Idempotency key cannot be reused"
                );

        when(recoveryService.recover(
                eq(key),
                eq("employee1"),
                anyString()
        )).thenThrow(conflict);

        assertThatThrownBy(() -> service.create(request, key))
                .isSameAs(conflict);
    }

    private CreateTicketRequest validRequest() {
        return new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "HIGH"
        );
    }
}
