
package com.agentic.helpdesk.ticket;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class IdempotencyMetadataCleanupScheduler {

    private final IdempotencyMetadataCleanupService cleanupService;

    public IdempotencyMetadataCleanupScheduler(
            IdempotencyMetadataCleanupService cleanupService
    ) {
        this.cleanupService = cleanupService;
    }

    @Scheduled(
            fixedDelayString =
                    "${helpdesk.idempotency.cleanup-interval-ms:3600000}"
    )
    public void scheduledCleanup() {
        cleanupService.deleteExpiredMetadata();
    }
}
