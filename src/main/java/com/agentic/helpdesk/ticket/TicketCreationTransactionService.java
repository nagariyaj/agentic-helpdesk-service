
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.CreateTicketRequest;
import com.agentic.helpdesk.api.dto.TicketResponse;
import com.agentic.helpdesk.config.IdempotencyProperties;
import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.IdempotencyRecord;
import com.agentic.helpdesk.entity.Ticket;
import com.agentic.helpdesk.entity.TicketStatus;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.repository.IdempotencyLockRepository;
import com.agentic.helpdesk.repository.IdempotencyRecordRepository;
import com.agentic.helpdesk.repository.TicketRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class TicketCreationTransactionService {

    private final EmployeeRepository employeeRepository;
    private final TicketRepository ticketRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final IdempotencyLockRepository idempotencyLockRepository;
    private final TicketIdGenerator ticketIdGenerator;
    private final TicketMapper ticketMapper;
    private final IdempotencyLifecycleService lifecycleService;
    private final IdempotencyProperties properties;
    private final Clock clock;

    public TicketCreationTransactionService(
            EmployeeRepository employeeRepository,
            TicketRepository ticketRepository,
            IdempotencyRecordRepository idempotencyRecordRepository,
            IdempotencyLockRepository idempotencyLockRepository,
            TicketIdGenerator ticketIdGenerator,
            TicketMapper ticketMapper,
            IdempotencyLifecycleService lifecycleService,
            IdempotencyProperties properties,
            Clock clock
    ) {
        this.employeeRepository = employeeRepository;
        this.ticketRepository = ticketRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.idempotencyLockRepository = idempotencyLockRepository;
        this.ticketIdGenerator = ticketIdGenerator;
        this.ticketMapper = ticketMapper;
        this.lifecycleService = lifecycleService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TicketCreationResult create(
            CreateTicketRequest request,
            UUID idempotencyKey
    ) {
        if (request == null || idempotencyKey == null) {
            throw new IllegalArgumentException(
                    "Request and idempotency key are required"
            );
        }

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException(
                    "Authentication is required"
            );
        }

        Employee employee = employeeRepository
                .findByUsername(authentication.getName())
                .orElseThrow(() ->
                        new AccessDeniedException(
                                "Authenticated employee was not found"
                        )
                );

        String payloadHash = TicketPayloadHasher.hash(request);

        // Acquire the lock before checking the key or allocating a ticket ID.
        idempotencyLockRepository.acquire(idempotencyKey);

        IdempotencyRecord existingRecord = idempotencyRecordRepository
                .findByIdempotencyKey(idempotencyKey)
                .orElse(null);

        Instant now = clock.instant();

        IdempotencyDecision decision = lifecycleService.evaluate(
                existingRecord,
                employee.getId(),
                payloadHash,
                now
        );

        if (decision == IdempotencyDecision.REPLAY) {
            TicketResponse response = ticketMapper.toResponse(
                    existingRecord.getTicket()
            );

            return new TicketCreationResult(response, true);
        }

        if (decision != IdempotencyDecision.NEW_REQUEST) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Idempotency key cannot be reused"
            );
        }

        Duration retryWindow = properties.getRetryWindow();
        Duration metadataRetention = properties.getExpiredKeyMetadataRetention();

        long retrySeconds = positiveSeconds(
                retryWindow,
                "Retry window"
        );

        long retentionSeconds = positiveSeconds(
                metadataRetention,
                "Metadata retention"
        );

        Instant expiresAt = now.plus(retryWindow);
        Instant metadataRetainUntil = expiresAt.plus(metadataRetention);

        String publicTicketId = ticketIdGenerator.generate(now);

        Ticket ticket = new Ticket(
                publicTicketId,
                employee,
                request.subject(),
                request.description(),
                ticketMapper.toCategory(request),
                ticketMapper.toPriority(request),
                TicketStatus.OPEN,
                now,
                now
        );

        Ticket savedTicket = ticketRepository.saveAndFlush(ticket);

        IdempotencyRecord record = new IdempotencyRecord(
                idempotencyKey,
                employee,
                payloadHash,
                savedTicket,
                now,
                expiresAt,
                metadataRetainUntil,
                retrySeconds,
                retentionSeconds
        );

        idempotencyRecordRepository.saveAndFlush(record);

        // Map the entity to a DTO before the transaction closes.
        TicketResponse response = ticketMapper.toResponse(savedTicket);

        return new TicketCreationResult(response, false);
    }

    private long positiveSeconds(Duration duration, String name) {
        if (duration == null || duration.isNegative() || duration.isZero()) {
            throw new IllegalStateException(
                    name + " must be positive"
            );
        }

        long seconds = duration.toSeconds();

        if (seconds <= 0) {
            throw new IllegalStateException(
                    name + " must be at least one second"
            );
        }

        return seconds;
    }
}
