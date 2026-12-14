
package com.agentic.helpdesk.integration;

import com.agentic.helpdesk.api.dto.CreateTicketRequest;
import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.ticket.IdempotencyMetadataCleanupService;
import com.agentic.helpdesk.ticket.TicketCreationService;
import java.sql.Timestamp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.sql.ResultSet;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyMetadataCleanupIntegrationTest
        extends PostgreSqlIntegrationTestBase {

    @Autowired
    private IdempotencyMetadataCleanupService cleanupService;

    @Autowired
    private TicketCreationService ticketCreationService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Employee employee;

    @BeforeEach
    void setUp() {
        employee = employeeRepository.saveAndFlush(
                new Employee(
                        "cleanup-" + UUID.randomUUID(),
                        "PUBLIC-" + UUID.randomUUID(),
                        "test-password-hash",
                        true,
                        Instant.now()
                )
        );

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        employee.getUsername(),
                        "not-used",
                        List.of()
                )
        );
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldDeleteOnlyRecordsPastMetadataRetentionDeadline() {
        UUID expiredKey = UUID.randomUUID();
        UUID retainedKey = UUID.randomUUID();

        String expiredTicketId = createTicket(expiredKey);
        String retainedTicketId = createTicket(retainedKey);

        moveRecordToPastRetentionDeadline(expiredKey);

        // Retry window has expired, but metadata retention has not.
        moveRecordToPastRetryWindow(retainedKey);

        int deletedCount = cleanupService.deleteExpiredMetadata();

        assertThat(deletedCount).isEqualTo(1);

        assertRecordExists(expiredKey, false);
        assertRecordExists(retainedKey, true);

        assertTicketExists(expiredTicketId);
        assertTicketExists(retainedTicketId);
    }

    @Test
    void shouldDeleteMetadataAtRetentionDeadline() {
        UUID key = UUID.randomUUID();
        String ticketId = createTicket(key);

        moveRecordToPastRetentionDeadline(key);

        int deletedCount = cleanupService.deleteExpiredMetadata();

        assertThat(deletedCount).isEqualTo(1);
        assertRecordExists(key, false);
        assertTicketExists(ticketId);
    }

    private String createTicket(UUID key) {
        return ticketCreationService.create(
                new CreateTicketRequest(
                        "Cleanup integration test",
                        "Testing idempotency metadata retention.",
                        "SOFTWARE",
                        "MEDIUM"
                ),
                key
        ).ticket().ticketId();
    }

    private void moveRecordToPastRetentionDeadline(UUID key) {
        updateRecordTimestamps(key, -31L * 24 * 60 * 60 - 1);
    }

    private void moveRecordToPastRetryWindow(UUID key) {
        updateRecordTimestamps(key, -2L * 24 * 60 * 60);
    }


    private void updateRecordTimestamps(UUID key, long ageSeconds) {

        Long[] durations = jdbcTemplate.queryForObject(
                """
                SELECT retry_window_seconds,
                       metadata_retention_seconds
                FROM idempotency_record
                WHERE idempotency_key = ?
                """,
                (rs, rowNum) -> new Long[] {
                        rs.getLong("retry_window_seconds"),
                        rs.getLong("metadata_retention_seconds")
                },
                key
        );

        if (durations == null) {
            throw new IllegalStateException(
                    "Idempotency record not found: " + key);
        }

        Instant createdAt = Instant.now().plusSeconds(ageSeconds);
        Instant expiresAt = createdAt.plusSeconds(durations[0]);
        Instant retainUntil = expiresAt.plusSeconds(durations[1]);

        jdbcTemplate.update(
                """
                UPDATE idempotency_record
                SET created_at = ?,
                    expires_at = ?,
                    metadata_retain_until = ?
                WHERE idempotency_key = ?
                """,
                Timestamp.from(createdAt),
                Timestamp.from(expiresAt),
                Timestamp.from(retainUntil),
                key
        );
    }


    private void assertRecordExists(UUID key, boolean expected) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_record
                WHERE idempotency_key = ?
                """,
                Integer.class,
                key
        );

        assertThat(count).isEqualTo(expected ? 1 : 0);
    }

    private void assertTicketExists(String ticketId) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM ticket
                WHERE ticket_id = ?
                """,
                Integer.class,
                ticketId
        );

        assertThat(count).isEqualTo(1);
    }
}
