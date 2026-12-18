
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.repository.IdempotencyRecordRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
public class IdempotencyMetadataCleanupService {

    private final IdempotencyRecordRepository repository;
    private final Clock clock;

    public IdempotencyMetadataCleanupService(
            IdempotencyRecordRepository repository,
            Clock clock
    ) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public int deleteExpiredMetadata() {
        Instant now = clock.instant();

        return repository.deleteExpiredMetadataRecords(now);
    }
}
