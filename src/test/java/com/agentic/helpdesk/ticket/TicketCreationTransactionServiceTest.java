
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.CreateTicketRequest;
import com.agentic.helpdesk.config.IdempotencyProperties;
import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.IdempotencyRecord;
import com.agentic.helpdesk.entity.Ticket;
import com.agentic.helpdesk.entity.TicketCategory;
import com.agentic.helpdesk.entity.TicketPriority;
import com.agentic.helpdesk.entity.TicketStatus;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.repository.IdempotencyLockRepository;
import com.agentic.helpdesk.repository.IdempotencyRecordRepository;
import com.agentic.helpdesk.repository.TicketRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TicketCreationTransactionServiceTest {

    private static final Instant NOW =
            Instant.parse("2026-12-14T10:00:00Z");

    private static final String TICKET_ID = "HD-2026-000001";

    private EmployeeRepository employeeRepository;
    private TicketRepository ticketRepository;
    private IdempotencyRecordRepository idempotencyRecordRepository;
    private IdempotencyLockRepository idempotencyLockRepository;
    private TicketIdGenerator ticketIdGenerator;
    private IdempotencyProperties properties;

    private Employee employee;
    private TicketMapper ticketMapper;
    private IdempotencyLifecycleService lifecycleService;
    private TicketCreationTransactionService service;

    @BeforeEach
    void setUp() {
        employeeRepository = mock(EmployeeRepository.class);
        ticketRepository = mock(TicketRepository.class);
        idempotencyRecordRepository =
                mock(IdempotencyRecordRepository.class);
        idempotencyLockRepository =
                mock(IdempotencyLockRepository.class);
        ticketIdGenerator = mock(TicketIdGenerator.class);
        properties = mock(IdempotencyProperties.class);

        employee = mock(Employee.class);

        when(employee.getId()).thenReturn(1L);
        when(employee.getPublicId()).thenReturn("EMP-1001");

        when(employeeRepository.findByUsername("employee1"))
                .thenReturn(Optional.of(employee));

        when(properties.getRetryWindow())
                .thenReturn(Duration.ofHours(24));

        when(properties.getExpiredKeyMetadataRetention())
                .thenReturn(Duration.ofDays(30));

        when(ticketIdGenerator.generate(NOW))
                .thenReturn(TICKET_ID);

        ticketMapper = new TicketMapper();
        lifecycleService = new IdempotencyLifecycleService();

        service = new TicketCreationTransactionService(
                employeeRepository,
                ticketRepository,
                idempotencyRecordRepository,
                idempotencyLockRepository,
                ticketIdGenerator,
                ticketMapper,
                lifecycleService,
                properties,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "employee1",
                        "password",
                        List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))
                )
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldCreateNewTicketAndIdempotencyRecord() {
        UUID key = UUID.randomUUID();

        CreateTicketRequest request = validRequest();

        when(ticketRepository.saveAndFlush(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TicketCreationResult result = service.create(request, key);

        assertThat(result.replayed()).isFalse();
        assertThat(result.ticket()).isNotNull();
        assertThat(result.ticket().ticketId()).isEqualTo(TICKET_ID);
        assertThat(result.ticket().status()).isEqualTo("OPEN");
        assertThat(result.ticket().requesterId()).isEqualTo("EMP-1001");

        verify(idempotencyLockRepository).acquire(key);
        verify(ticketRepository).saveAndFlush(any(Ticket.class));
        verify(idempotencyRecordRepository)
                .saveAndFlush(any(IdempotencyRecord.class));
        verify(ticketIdGenerator).generate(NOW);
    }

    @Test
    void shouldReturnOriginalTicketForMatchingRetry() {
        UUID key = UUID.randomUUID();

        CreateTicketRequest request = validRequest();

        String payloadHash = TicketPayloadHasher.hash(request);

        IdempotencyRecord existingRecord =
                existingRecord(key, payloadHash, NOW.plusSeconds(3600));

        when(idempotencyRecordRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existingRecord));

        TicketCreationResult result = service.create(request, key);

        assertThat(result.replayed()).isTrue();
        assertThat(result.ticket().ticketId()).isEqualTo(TICKET_ID);

        verify(idempotencyLockRepository).acquire(key);
        verify(ticketIdGenerator, never()).generate(any());
        verify(ticketRepository, never()).saveAndFlush(any());
        verify(idempotencyRecordRepository, never())
                .saveAndFlush(any());
    }

    @Test
    void shouldRejectDifferentPayloadForSameKey() {
        UUID key = UUID.randomUUID();

        CreateTicketRequest request = validRequest();

        IdempotencyRecord existingRecord =
                existingRecord(key, "different-payload-hash",
                        NOW.plusSeconds(3600));

        when(idempotencyRecordRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existingRecord));

        assertThatThrownBy(() -> service.create(request, key))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception ->
                        assertThat(((ResponseStatusException) exception)
                                .getStatusCode())
                                .isEqualTo(HttpStatus.CONFLICT)
                );

        verify(ticketIdGenerator, never()).generate(any());
        verify(ticketRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectExpiredIdempotencyKey() {
        UUID key = UUID.randomUUID();

        CreateTicketRequest request = validRequest();

        String payloadHash = TicketPayloadHasher.hash(request);

        IdempotencyRecord existingRecord =
                existingRecord(key, payloadHash, NOW.minusSeconds(1));

        when(idempotencyRecordRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existingRecord));

        assertThatThrownBy(() -> service.create(request, key))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception ->
                        assertThat(((ResponseStatusException) exception)
                                .getStatusCode())
                                .isEqualTo(HttpStatus.CONFLICT)
                );

        verify(idempotencyLockRepository).acquire(key);
        verify(ticketIdGenerator, never()).generate(any());
        verify(ticketRepository, never()).saveAndFlush(any());
        verify(idempotencyRecordRepository, never())
                .saveAndFlush(any());
    }
    @Test
    void shouldRejectAnotherEmployeeReusingSameKey() {
        UUID key = UUID.randomUUID();

        CreateTicketRequest request = validRequest();

        String payloadHash = TicketPayloadHasher.hash(request);

        Employee anotherEmployee = mock(Employee.class);
        when(anotherEmployee.getId()).thenReturn(2L);

        when(employeeRepository.findByUsername("employee1"))
                .thenReturn(Optional.of(anotherEmployee));

        IdempotencyRecord existingRecord =
                existingRecord(key, payloadHash, NOW.plusSeconds(3600));

        when(idempotencyRecordRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existingRecord));

        assertThatThrownBy(() -> service.create(request, key))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception ->
                        assertThat(((ResponseStatusException) exception)
                                .getStatusCode())
                                .isEqualTo(HttpStatus.CONFLICT)
                );

        verify(idempotencyLockRepository).acquire(key);
        verify(ticketIdGenerator, never()).generate(any());
        verify(ticketRepository, never()).saveAndFlush(any());
        verify(idempotencyRecordRepository, never())
                .saveAndFlush(any());
    }

    private CreateTicketRequest validRequest() {
        return new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "HIGH"
        );
    }

    private IdempotencyRecord existingRecord(
            UUID key,
            String payloadHash,
            Instant expiresAt
    ) {
        Employee existingEmployee = employee;

        Ticket existingTicket = mock(Ticket.class);

        when(existingTicket.getTicketId()).thenReturn(TICKET_ID);
        when(existingTicket.getSubject()).thenReturn("Laptop issue");
        when(existingTicket.getDescription())
                .thenReturn("Laptop is not starting");
        when(existingTicket.getCategory()).thenReturn(TicketCategory.HARDWARE);
        when(existingTicket.getPriority()).thenReturn(TicketPriority.HIGH);
        when(existingTicket.getStatus()).thenReturn(TicketStatus.OPEN);
        when(existingTicket.getCreatedAt()).thenReturn(NOW);
        when(existingTicket.getUpdatedAt()).thenReturn(NOW);
        when(existingTicket.getRequester()).thenReturn(existingEmployee);

        IdempotencyRecord record = mock(IdempotencyRecord.class);

        when(record.getEmployee()).thenReturn(existingEmployee);
        when(record.getPayloadHash()).thenReturn(payloadHash);
        when(record.getExpiresAt()).thenReturn(expiresAt);
        when(record.getTicket()).thenReturn(existingTicket);

        return record;
    }
}
