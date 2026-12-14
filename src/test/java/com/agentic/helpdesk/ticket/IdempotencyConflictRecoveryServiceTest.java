
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.IdempotencyRecord;
import com.agentic.helpdesk.entity.Ticket;
import com.agentic.helpdesk.entity.TicketCategory;
import com.agentic.helpdesk.entity.TicketPriority;
import com.agentic.helpdesk.entity.TicketStatus;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.repository.IdempotencyRecordRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class IdempotencyConflictRecoveryServiceTest {

    private static final Instant NOW =
            Instant.parse("2026-12-14T10:00:00Z");

    private static final String TICKET_ID = "HD-2026-000001";

    private EmployeeRepository employeeRepository;
    private IdempotencyRecordRepository idempotencyRecordRepository;
    private IdempotencyLifecycleService lifecycleService;
    private TicketMapper ticketMapper;
    private IdempotencyConflictRecoveryService recoveryService;

    private Employee currentEmployee;
    private Employee originalEmployee;

    @BeforeEach
    void setUp() {
        employeeRepository = mock(EmployeeRepository.class);
        idempotencyRecordRepository =
                mock(IdempotencyRecordRepository.class);

        lifecycleService = new IdempotencyLifecycleService();
        ticketMapper = new TicketMapper();

        currentEmployee = mock(Employee.class);
        originalEmployee = mock(Employee.class);

        when(currentEmployee.getId()).thenReturn(1L);
        when(currentEmployee.getPublicId()).thenReturn("EMP-1001");

        when(originalEmployee.getId()).thenReturn(1L);
        when(originalEmployee.getPublicId()).thenReturn("EMP-1001");

        when(employeeRepository.findByUsername("employee1"))
                .thenReturn(Optional.of(currentEmployee));

        recoveryService = new IdempotencyConflictRecoveryService(
                employeeRepository,
                idempotencyRecordRepository,
                lifecycleService,
                ticketMapper,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void shouldRecoverOriginalTicketForMatchingRequest() {
        UUID key = UUID.randomUUID();
        String payloadHash = "matching-payload-hash";

        IdempotencyRecord record = existingRecord(
                payloadHash,
                originalEmployee,
                NOW.plusSeconds(3600)
        );

        when(idempotencyRecordRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(record));

        Optional<TicketCreationResult> result =
                recoveryService.recover(key, "employee1", payloadHash);

        assertThat(result).isPresent();
        assertThat(result.get().replayed()).isTrue();
        assertThat(result.get().ticket().ticketId()).isEqualTo(TICKET_ID);
        assertThat(result.get().ticket().requesterId())
                .isEqualTo("EMP-1001");
    }

    @Test
    void shouldRejectDifferentEmployeeDuringRecovery() {
        UUID key = UUID.randomUUID();
        String payloadHash = "matching-payload-hash";

        when(currentEmployee.getId()).thenReturn(2L);

        IdempotencyRecord record = existingRecord(
                payloadHash,
                originalEmployee,
                NOW.plusSeconds(3600)
        );

        when(idempotencyRecordRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(record));

        assertThatThrownBy(() ->
                recoveryService.recover(key, "employee1", payloadHash)
        )
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception ->
                        assertThat(((ResponseStatusException) exception)
                                .getStatusCode())
                                .isEqualTo(HttpStatus.CONFLICT)
                );
    }

    @Test
    void shouldRejectDifferentPayloadDuringRecovery() {
        UUID key = UUID.randomUUID();

        IdempotencyRecord record = existingRecord(
                "original-payload-hash",
                originalEmployee,
                NOW.plusSeconds(3600)
        );

        when(idempotencyRecordRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(record));

        assertThatThrownBy(() ->
                recoveryService.recover(
                        key,
                        "employee1",
                        "different-payload-hash"
                )
        )
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception ->
                        assertThat(((ResponseStatusException) exception)
                                .getStatusCode())
                                .isEqualTo(HttpStatus.CONFLICT)
                );
    }

    @Test
    void shouldReturnEmptyWhenNoExistingRecordIsFound() {
        UUID key = UUID.randomUUID();

        when(idempotencyRecordRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        Optional<TicketCreationResult> result =
                recoveryService.recover(
                        key,
                        "employee1",
                        "some-payload-hash"
                );

        assertThat(result).isEmpty();

        verify(employeeRepository, never()).findByUsername(anyString());
    }

    private IdempotencyRecord existingRecord(
            String payloadHash,
            Employee owner,
            Instant expiresAt
    ) {
        Ticket ticket = mock(Ticket.class);

        when(ticket.getTicketId()).thenReturn(TICKET_ID);
        when(ticket.getSubject()).thenReturn("Laptop issue");
        when(ticket.getDescription())
                .thenReturn("Laptop is not starting");
        when(ticket.getCategory()).thenReturn(TicketCategory.HARDWARE);
        when(ticket.getPriority()).thenReturn(TicketPriority.HIGH);
        when(ticket.getStatus()).thenReturn(TicketStatus.OPEN);
        when(ticket.getCreatedAt()).thenReturn(NOW);
        when(ticket.getUpdatedAt()).thenReturn(NOW);
        when(ticket.getRequester()).thenReturn(owner);

        IdempotencyRecord record = mock(IdempotencyRecord.class);

        when(record.getEmployee()).thenReturn(owner);
        when(record.getPayloadHash()).thenReturn(payloadHash);
        when(record.getExpiresAt()).thenReturn(expiresAt);
        when(record.getTicket()).thenReturn(ticket);

        return record;
    }
}
