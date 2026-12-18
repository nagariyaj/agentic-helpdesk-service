package com.agentic.helpdesk.api.dto;

import java.time.Instant;

public record TicketResponse(
        String ticketId,
        String subject,
        String description,
        String category,
        String priority,
        String status,
        Instant createdAt,
        Instant updatedAt,
        String requesterId
) {
}