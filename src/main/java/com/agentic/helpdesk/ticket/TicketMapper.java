package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.TicketResponse;
import com.agentic.helpdesk.entity.Ticket;
import org.springframework.stereotype.Component;
import com.agentic.helpdesk.api.dto.CreateTicketRequest;
import com.agentic.helpdesk.entity.TicketCategory;
import com.agentic.helpdesk.entity.TicketPriority;

@Component
public class TicketMapper {

    public TicketResponse toResponse(Ticket ticket) {
        return new TicketResponse(
                ticket.getTicketId(),
                ticket.getSubject(),
                ticket.getDescription(),
                ticket.getCategory().name(),
                ticket.getPriority().name(),
                ticket.getStatus().name(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getRequester().getPublicId()
        );
    }
    public TicketCategory toCategory(CreateTicketRequest request) {
        return TicketCategory.valueOf(request.category());
    }

    public TicketPriority toPriority(CreateTicketRequest request) {
        return TicketPriority.valueOf(request.priority());
    }
}