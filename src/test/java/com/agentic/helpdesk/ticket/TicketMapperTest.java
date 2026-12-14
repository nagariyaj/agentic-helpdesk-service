
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.TicketResponse;
import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.Ticket;
import com.agentic.helpdesk.entity.TicketCategory;
import com.agentic.helpdesk.entity.TicketPriority;
import com.agentic.helpdesk.entity.TicketStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import com.agentic.helpdesk.api.dto.CreateTicketRequest;
import com.agentic.helpdesk.entity.TicketCategory;
import com.agentic.helpdesk.entity.TicketPriority;

class TicketMapperTest {

    private final TicketMapper mapper = new TicketMapper();

    @Test
    void shouldMapTicketToResponseWithoutExposingInternalIds() {
        Instant createdAt = Instant.parse("2026-12-13T10:00:00Z");
        Instant updatedAt = createdAt;

        Employee employee = new Employee(
                "employee1",
                "EMP-1001",
                "encoded-password",
                true,
                createdAt
        );

        Ticket ticket = new Ticket(
                "HD-2026-000001",
                employee,
                "Laptop issue",
                "Laptop is not starting",
                TicketCategory.HARDWARE,
                TicketPriority.HIGH,
                TicketStatus.OPEN,
                createdAt,
                updatedAt
        );

        TicketResponse response = mapper.toResponse(ticket);

        assertThat(response.ticketId()).isEqualTo("HD-2026-000001");
        assertThat(response.subject()).isEqualTo("Laptop issue");
        assertThat(response.description()).isEqualTo("Laptop is not starting");
        assertThat(response.category()).isEqualTo("HARDWARE");
        assertThat(response.priority()).isEqualTo("HIGH");
        assertThat(response.status()).isEqualTo("OPEN");
        assertThat(response.createdAt()).isEqualTo(createdAt);
        assertThat(response.updatedAt()).isEqualTo(updatedAt);
        assertThat(response.requesterId()).isEqualTo("EMP-1001");
    }
    @Test
    void shouldConvertRequestCategoryToEnum() {
        CreateTicketRequest request = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "hardware",
                "high"
        );

        assertThat(mapper.toCategory(request))
                .isEqualTo(TicketCategory.HARDWARE);
    }

    @Test
    void shouldConvertRequestPriorityToEnum() {
        CreateTicketRequest request = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "software",
                "critical"
        );

        assertThat(mapper.toPriority(request))
                .isEqualTo(TicketPriority.CRITICAL);
    }
}
