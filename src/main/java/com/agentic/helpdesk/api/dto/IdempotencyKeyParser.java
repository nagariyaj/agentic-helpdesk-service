
package com.agentic.helpdesk.api.dto;

import java.util.UUID;

public final class IdempotencyKeyParser {

    private IdempotencyKeyParser() {
    }

    public static UUID parse(String value) {
        if (value == null || !value.matches(
                "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
        )) {
            throw new IllegalArgumentException(
                    "Idempotency-Key must be a valid UUID"
            );
        }

        return UUID.fromString(value);
    }
}
