package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.IdempotencyRecord;
import com.agentic.helpdesk.entity.Ticket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class IdempotencyLifecycleServiceTest {

    private IdempotencyLifecycleService service;
    private Employee employee;
    private Employee anotherEmployee;
    private IdempotencyRecord record;

    private final Instant createdAt =
            Instant.parse("2026-12-13T10:00:00Z");

    private final Instant expiresAt =
            Instant.parse("2026-12-14T10:00:00Z");

    private final String payloadHash = "a".repeat(64);

    @BeforeEach
    void setUp() {
        service = new IdempotencyLifecycleService();

        employee = mock(Employee.class);
        when(employee.getId()).thenReturn(1L);

        anotherEmployee = mock(Employee.class);
        when(anotherEmployee.getId()).thenReturn(2L);

        Ticket ticket = new Ticket(
                "HD-2026-000001",
                employee,
                "Laptop issue",
                "Laptop is not starting",
                com.agentic.helpdesk.entity.TicketCategory.HARDWARE,
                com.agentic.helpdesk.entity.TicketPriority.HIGH,
                com.agentic.helpdesk.entity.TicketStatus.OPEN,
                createdAt,
                createdAt
        );

        record = new IdempotencyRecord(
                UUID.randomUUID(),
                employee,
                payloadHash,
                ticket,
                createdAt,
                expiresAt,
                expiresAt.plusSeconds(30L * 24 * 60 * 60),
                86400,
                2592000
        );
    }

    @Test
    void shouldIdentifyNewRequest() {
        assertEquals(
                IdempotencyDecision.NEW_REQUEST,
                service.evaluate(
                        null, 1L, payloadHash, createdAt)
        );
    }

    @Test
    void shouldAllowMatchingRetryBeforeExpiry() {
        assertEquals(
                IdempotencyDecision.REPLAY,
                service.evaluate(
                        record, 1L, payloadHash,
                        expiresAt.minusNanos(1))
        );
    }

    @Test
    void shouldRejectDifferentPayload() {
        assertEquals(
                IdempotencyDecision.PAYLOAD_CONFLICT,
                service.evaluate(
                        record, 1L, "b".repeat(64), createdAt)
        );
    }

    @Test
    void shouldRejectDifferentEmployee() {
        assertEquals(
                IdempotencyDecision.OWNER_CONFLICT,
                service.evaluate(
                        record, 2L, payloadHash, createdAt)
        );
    }

    @Test
    void shouldRejectExpiredKey() {
        assertEquals(
                IdempotencyDecision.EXPIRED,
                service.evaluate(
                        record, 1L, payloadHash, expiresAt.plusNanos(1))
        );
    }

    @Test
    void shouldRejectAtExactExpiryBoundary() {
        assertEquals(
                IdempotencyDecision.EXPIRED,
                service.evaluate(
                        record, 1L, payloadHash, expiresAt)
        );
    }
}