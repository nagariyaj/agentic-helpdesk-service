
package com.agentic.helpdesk.api.dto;

import com.agentic.helpdesk.ticket.TicketCreationResult;
import com.agentic.helpdesk.ticket.TicketCreationService;
import com.agentic.helpdesk.ticket.TicketMapper;
import com.agentic.helpdesk.ticket.TicketService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final TicketMapper ticketMapper;
    private final TicketCreationService ticketCreationService;

    public TicketController(
            TicketService ticketService,
            TicketMapper ticketMapper,
            TicketCreationService ticketCreationService
    ) {
        this.ticketService = ticketService;
        this.ticketMapper = ticketMapper;
        this.ticketCreationService = ticketCreationService;
    }

    @PostMapping
    public ResponseEntity<TicketResponse> createTicket(
            @Valid @RequestBody CreateTicketRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey
    ) {
        TicketCreationResult result = ticketCreationService.create(
                request,
                IdempotencyKeyParser.parse(idempotencyKey)
        );

        URI location = URI.create(
                "/api/v1/tickets/" + result.ticket().ticketId()
        );

        HttpStatus status = result.replayed()
                ? HttpStatus.OK
                : HttpStatus.CREATED;

        return ResponseEntity
                .status(status)
                .location(location)
                .body(result.ticket());
    }

    @GetMapping("/{ticketId}")
    public ResponseEntity<TicketResponse> getTicket(
            @PathVariable String ticketId
    ) {
        return ResponseEntity.ok(
                ticketMapper.toResponse(
                        ticketService.getTicketByPublicId(ticketId)
                )
        );
    }
}
