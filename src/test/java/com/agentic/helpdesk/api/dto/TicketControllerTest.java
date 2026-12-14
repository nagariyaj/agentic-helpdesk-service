
package com.agentic.helpdesk.api.dto;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.Ticket;
import com.agentic.helpdesk.entity.TicketCategory;
import com.agentic.helpdesk.entity.TicketPriority;
import com.agentic.helpdesk.entity.TicketStatus;
import com.agentic.helpdesk.ticket.TicketCreationResult;
import com.agentic.helpdesk.ticket.TicketCreationService;
import com.agentic.helpdesk.ticket.TicketMapper;
import com.agentic.helpdesk.ticket.TicketService;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TicketControllerTest {

    private final TicketService ticketService =
            mock(TicketService.class);

    private final TicketCreationService ticketCreationService =
            mock(TicketCreationService.class);

    private final TicketMapper ticketMapper = new TicketMapper();

    private final TicketController controller =
            new TicketController(
                    ticketService,
                    ticketMapper,
                    ticketCreationService
            );

    @Test
    void shouldReturnTicketResponse() {
        Instant now = Instant.parse("2026-12-13T10:00:00Z");

        Employee employee = new Employee(
                "employee1", "EMP-1001", "encoded-password", true, now
        );

        Ticket ticket = new Ticket(
                "HD-2026-000001",
                employee,
                "Laptop issue",
                "Laptop is not starting",
                TicketCategory.HARDWARE,
                TicketPriority.HIGH,
                TicketStatus.OPEN,
                now,
                now
        );

        when(ticketService.getTicketByPublicId("HD-2026-000001"))
                .thenReturn(ticket);

        ResponseEntity<TicketResponse> response =
                controller.getTicket("HD-2026-000001");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().ticketId())
                .isEqualTo("HD-2026-000001");
        assertThat(response.getBody().requesterId())
                .isEqualTo("EMP-1001");

        verify(ticketService).getTicketByPublicId("HD-2026-000001");
    }

    @Test
    void shouldReturnCreatedForNewTicket() {
        UUID key = UUID.randomUUID();

        TicketResponse ticketResponse = createTicketResponse();

        when(ticketCreationService.create(
                any(CreateTicketRequest.class),
                eq(key)
        )).thenReturn(new TicketCreationResult(ticketResponse, false));

        ResponseEntity<TicketResponse> response =
                controller.createTicket(
                        new CreateTicketRequest(
                                "Laptop issue",
                                "Laptop is not starting",
                                "HARDWARE",
                                "HIGH"
                        ),
                        key.toString()
                );

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(response.getHeaders().getLocation().toString())
                .isEqualTo("/api/v1/tickets/HD-2026-000001");

        assertThat(response.getBody()).isEqualTo(ticketResponse);

        verify(ticketCreationService).create(
                any(CreateTicketRequest.class),
                eq(key)
        );
    }

    @Test
    void shouldReturnOkForIdempotentReplay() {
        UUID key = UUID.randomUUID();

        TicketResponse ticketResponse = createTicketResponse();

        when(ticketCreationService.create(
                any(CreateTicketRequest.class),
                eq(key)
        )).thenReturn(new TicketCreationResult(ticketResponse, true));

        ResponseEntity<TicketResponse> response =
                controller.createTicket(
                        new CreateTicketRequest(
                                "Laptop issue",
                                "Laptop is not starting",
                                "HARDWARE",
                                "HIGH"
                        ),
                        key.toString()
                );

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.OK);

        assertThat(response.getHeaders().getLocation().toString())
                .isEqualTo("/api/v1/tickets/HD-2026-000001");

        assertThat(response.getBody()).isEqualTo(ticketResponse);
    }

    private TicketResponse createTicketResponse() {
        Instant now = Instant.parse("2026-12-13T10:00:00Z");

        return new TicketResponse(
                "HD-2026-000001",
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "HIGH",
                "OPEN",
                now,
                now,
                "EMP-1001"
        );
    }
}
