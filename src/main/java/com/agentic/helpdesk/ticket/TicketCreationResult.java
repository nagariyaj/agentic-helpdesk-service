
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.TicketResponse;

public record TicketCreationResult(
        TicketResponse ticket,
        boolean replayed
) {
}
