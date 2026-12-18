
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.entity.Ticket;
import com.agentic.helpdesk.repository.TicketRepository;
import com.agentic.helpdesk.security.TicketAccessPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketService {

    private static final String TICKET_NOT_FOUND = "Ticket not found";

    private static final String TICKET_ID_PATTERN =
            "^HD-[0-9]{4}-[0-9]{6}$";

    private final TicketRepository ticketRepository;
    private final TicketAccessPolicy ticketAccessPolicy;

    public TicketService(
            TicketRepository ticketRepository,
            TicketAccessPolicy ticketAccessPolicy
    ) {
        this.ticketRepository = ticketRepository;
        this.ticketAccessPolicy = ticketAccessPolicy;
    }

    @Transactional(readOnly = true)
    public Ticket getTicketByPublicId(String ticketId) {

        if (ticketId == null || !ticketId.matches(TICKET_ID_PATTERN)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid ticket ID"
            );
        }

        Ticket ticket = ticketRepository.findByTicketId(ticketId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                TICKET_NOT_FOUND
                        )
                );

        if (!ticketAccessPolicy.canAccess(ticket)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    TICKET_NOT_FOUND
            );
        }

        return ticket;
    }
}
