package com.agentic.helpdesk.ticket;

public enum IdempotencyDecision {
    NEW_REQUEST,
    REPLAY,
    PAYLOAD_CONFLICT,
    OWNER_CONFLICT,
    EXPIRED
}