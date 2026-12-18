package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.Ticket;
import com.agentic.helpdesk.entity.TicketCategory;
import com.agentic.helpdesk.entity.TicketPriority;
import com.agentic.helpdesk.entity.TicketStatus;
import com.agentic.helpdesk.repository.TicketRepository;
import com.agentic.helpdesk.security.TicketAccessPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TicketServiceTest {

    private final TicketRepository ticketRepository = mock(TicketRepository.class);
    private final TicketAccessPolicy accessPolicy = mock(TicketAccessPolicy.class);
    private final TicketService ticketService = new TicketService(ticketRepository, accessPolicy);

    @Test
    void returnsTicketWhenAccessPolicyAllowsIt() {
        Ticket ticket = ticket();
        when(ticketRepository.findByTicketId("HD-2026-000001")).thenReturn(Optional.of(ticket));
        when(accessPolicy.canAccess(ticket)).thenReturn(true);

        assertThat(ticketService.getTicketByPublicId("HD-2026-000001")).isSameAs(ticket);
        verify(accessPolicy).canAccess(ticket);
    }

    @Test
    void hidesInaccessibleTicketAsNotFound() {
        Ticket ticket = ticket();
        when(ticketRepository.findByTicketId("HD-2026-000001")).thenReturn(Optional.of(ticket));
        when(accessPolicy.canAccess(ticket)).thenReturn(false);

        assertNotFound("HD-2026-000001");
        verify(accessPolicy).canAccess(ticket);
    }

    @Test
    void returnsSameNotFoundForMissingTicket() {
        when(ticketRepository.findByTicketId("HD-2026-000001")).thenReturn(Optional.empty());

        assertNotFound("HD-2026-000001");
    }

    private void assertNotFound(String ticketId) {
        assertThatThrownBy(() -> ticketService.getTicketByPublicId(ticketId))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(exception -> {
                ResponseStatusException response = (ResponseStatusException) exception;
                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                assertThat(response.getReason()).isEqualTo("Ticket not found");
            });
    }

    private static Ticket ticket() {
        Employee requester = new Employee(
            "jane",
            "EMP-17",
            "not-used-by-service",
            true,
            Instant.parse("2026-01-01T00:00:00Z")
        );
        return new Ticket(
            "HD-2026-000001",
            requester,
            "Subject",
            "Description",
            TicketCategory.HARDWARE,
            TicketPriority.MEDIUM,
            TicketStatus.OPEN,
            Instant.parse("2026-01-01T00:00:00Z"),
            Instant.parse("2026-01-01T00:00:00Z")
        );
    }
}
