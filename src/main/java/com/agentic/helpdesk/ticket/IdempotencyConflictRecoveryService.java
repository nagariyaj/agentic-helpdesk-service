
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.TicketResponse;
import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.IdempotencyRecord;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.repository.IdempotencyRecordRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
public class IdempotencyConflictRecoveryService {

    private final EmployeeRepository employeeRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final IdempotencyLifecycleService lifecycleService;
    private final TicketMapper ticketMapper;
    private final Clock clock;

    public IdempotencyConflictRecoveryService(
            EmployeeRepository employeeRepository,
            IdempotencyRecordRepository idempotencyRecordRepository,
            IdempotencyLifecycleService lifecycleService,
            TicketMapper ticketMapper,
            Clock clock
    ) {
        this.employeeRepository = employeeRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.lifecycleService = lifecycleService;
        this.ticketMapper = ticketMapper;
        this.clock = clock;
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            readOnly = true
    )
    public Optional<TicketCreationResult> recover(
            UUID idempotencyKey,
            String username,
            String payloadHash
    ) {
        IdempotencyRecord existingRecord =
                idempotencyRecordRepository
                        .findByIdempotencyKey(idempotencyKey)
                        .orElse(null);

        if (existingRecord == null) {
            return Optional.empty();
        }

        Employee employee = employeeRepository
                .findByUsername(username)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Idempotency key cannot be reused"
                        )
                );

        IdempotencyDecision decision = lifecycleService.evaluate(
                existingRecord,
                employee.getId(),
                payloadHash,
                clock.instant()
        );

        if (decision == IdempotencyDecision.REPLAY) {
            TicketResponse response = ticketMapper.toResponse(
                    existingRecord.getTicket()
            );

            return Optional.of(
                    new TicketCreationResult(response, true)
            );
        }

        throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Idempotency key cannot be reused"
        );
    }
}
