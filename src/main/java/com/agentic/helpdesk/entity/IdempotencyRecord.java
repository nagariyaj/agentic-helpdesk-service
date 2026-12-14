package com.agentic.helpdesk.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "idempotency_record",
    uniqueConstraints = @UniqueConstraint(name = "uk_idempotency_ticket", columnNames = "ticket_id")
)
public class IdempotencyRecord {

    @Id
    @Column(name = "idempotency_key", nullable = false)
    private UUID idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "payload_hash", nullable = false, length = 64)
    private String payloadHash;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false, unique = true)
    private Ticket ticket;

    @Column(name = "created_at", nullable = false, columnDefinition = "TIMESTAMPTZ")
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, columnDefinition = "TIMESTAMPTZ")
    private Instant expiresAt;

    @Column(name = "metadata_retain_until", nullable = false, columnDefinition = "TIMESTAMPTZ")
    private Instant metadataRetainUntil;

    @Column(name = "retry_window_seconds", nullable = false)
    private long retryWindowSeconds;

    @Column(name = "metadata_retention_seconds", nullable = false)
    private long metadataRetentionSeconds;

    protected IdempotencyRecord() {
    }

    public IdempotencyRecord(
        UUID idempotencyKey,
        Employee employee,
        String payloadHash,
        Ticket ticket,
        Instant createdAt,
        Instant expiresAt,
        Instant metadataRetainUntil,
        long retryWindowSeconds,
        long metadataRetentionSeconds
    ) {
        this.idempotencyKey = idempotencyKey;
        this.employee = employee;
        this.payloadHash = payloadHash;
        this.ticket = ticket;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.metadataRetainUntil = metadataRetainUntil;
        this.retryWindowSeconds = retryWindowSeconds;
        this.metadataRetentionSeconds = metadataRetentionSeconds;
    }

    public UUID getIdempotencyKey() {
        return idempotencyKey;
    }

    public Employee getEmployee() {
        return employee;
    }

    public String getPayloadHash() {
        return payloadHash;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getMetadataRetainUntil() {
        return metadataRetainUntil;
    }

    public long getRetryWindowSeconds() {
        return retryWindowSeconds;
    }

    public long getMetadataRetentionSeconds() {
        return metadataRetentionSeconds;
    }
}
