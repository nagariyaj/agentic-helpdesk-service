package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.entity.IdempotencyRecord;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Objects;

@Service
public class IdempotencyLifecycleService {

    public IdempotencyDecision evaluate(
            IdempotencyRecord existingRecord,
            Long employeeId,
            String payloadHash,
            Instant currentTime) {

        Objects.requireNonNull(employeeId, "Employee ID must not be null");
        Objects.requireNonNull(payloadHash, "Payload hash must not be null");
        Objects.requireNonNull(currentTime, "Current time must not be null");

        if (existingRecord == null) {
            return IdempotencyDecision.NEW_REQUEST;
        }

        if (!Objects.equals(existingRecord.getEmployee().getId(), employeeId)) {
            return IdempotencyDecision.OWNER_CONFLICT;
        }

        if (!existingRecord.getPayloadHash().equals(payloadHash)) {
            return IdempotencyDecision.PAYLOAD_CONFLICT;
        }

        if (!currentTime.isBefore(existingRecord.getExpiresAt())) {
            return IdempotencyDecision.EXPIRED;
        }

        return IdempotencyDecision.REPLAY;
    }
}