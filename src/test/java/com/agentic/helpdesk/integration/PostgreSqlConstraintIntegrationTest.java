
package com.agentic.helpdesk.integration;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PostgreSqlConstraintIntegrationTest
        extends PostgreSqlIntegrationTestBase {

    private static final Instant CREATED_AT =
            Instant.parse("2026-12-14T10:00:00Z");

    private static final long RETRY_SECONDS = 86400L;
    private static final long RETENTION_SECONDS = 2592000L;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EmployeeRepository employeeRepository;

    private Employee employee;

    @BeforeEach
    void setUp() {
        employee = createEmployee("constraint-" + UUID.randomUUID());
    }

    @Test
    void shouldRejectDuplicateEmployeeUsername() {
        assertThatThrownBy(() ->
                createEmployee(employee.getUsername())
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectDuplicatePublicTicketId() {
        insertTicket(employee.getId(), "HD-2026-000101");

        assertThatThrownBy(() ->
                insertTicket(employee.getId(), "HD-2026-000101")
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectTicketWithNonexistentRequester() {
        assertThatThrownBy(() ->
                insertTicket(999999999L, "HD-2026-000102")
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectDuplicateIdempotencyKey() {
        UUID key = UUID.randomUUID();

        Long firstTicketId =
                insertTicket(employee.getId(), "HD-2026-000103");

        Long secondTicketId =
                insertTicket(employee.getId(), "HD-2026-000104");

        insertIdempotencyRecord(key, employee.getId(), firstTicketId);

        assertThatThrownBy(() ->
                insertIdempotencyRecord(
                        key,
                        employee.getId(),
                        secondTicketId
                )
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectIdempotencyRecordWithMismatchedTicketOwner() {
        Employee anotherEmployee =
                createEmployee("constraint-" + UUID.randomUUID());

        Long ticketId =
                insertTicket(employee.getId(), "HD-2026-000105");

        assertThatThrownBy(() ->
                insertIdempotencyRecord(
                        UUID.randomUUID(),
                        anotherEmployee.getId(),
                        ticketId
                )
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectUnsupportedTicketCategory() {
        assertThatThrownBy(() ->
                insertTicket(
                        employee.getId(),
                        "HD-2026-000106",
                        "INVALID_CATEGORY",
                        "HIGH",
                        "OPEN"
                )
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectUnsupportedTicketPriority() {
        assertThatThrownBy(() ->
                insertTicket(
                        employee.getId(),
                        "HD-2026-000107",
                        "SOFTWARE",
                        "URGENT",
                        "OPEN"
                )
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectUnsupportedTicketStatus() {
        assertThatThrownBy(() ->
                insertTicket(
                        employee.getId(),
                        "HD-2026-000108",
                        "SOFTWARE",
                        "HIGH",
                        "INVALID"
                )
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectInvalidPublicTicketIdFormat() {
        assertThatThrownBy(() ->
                insertTicket(
                        employee.getId(),
                        "INVALID-TICKET-ID",
                        "SOFTWARE",
                        "HIGH",
                        "OPEN"
                )
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldContainCompositeOwnershipUniqueConstraint() {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM pg_constraint
                WHERE conname = 'uk_ticket_id_requester_id'
                  AND contype = 'u'
                """,
                Integer.class
        );

        assertThat(count).isEqualTo(1);
    }

    @Test
    void shouldCreateExpectedDatabaseIndexes() {
        Integer ticketIndexCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM pg_indexes
                WHERE schemaname = 'public'
                  AND indexname = 'idx_ticket_requester_created_at'
                """,
                Integer.class
        );

        Integer idempotencyIndexCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM pg_indexes
                WHERE schemaname = 'public'
                  AND indexname = 'idx_idempotency_metadata_retain_until'
                """,
                Integer.class
        );

        assertThat(ticketIndexCount).isEqualTo(1);
        assertThat(idempotencyIndexCount).isEqualTo(1);
    }

    private Employee createEmployee(String username) {
        return employeeRepository.saveAndFlush(
                new Employee(
                        username,
                        "PUBLIC-" + UUID.randomUUID(),
                        "test-password-hash",
                        true,
                        Instant.now()
                )
        );
    }

    private Long insertTicket(Long requesterId, String publicId) {
        return insertTicket(
                requesterId,
                publicId,
                "SOFTWARE",
                "HIGH",
                "OPEN"
        );
    }

    private Long insertTicket(
            Long requesterId,
            String publicId,
            String category,
            String priority,
            String status
    ) {
        return jdbcTemplate.queryForObject(
                """
                INSERT INTO ticket (
                    ticket_id,
                    requester_id,
                    subject,
                    description,
                    category,
                    priority,
                    status,
                    created_at,
                    updated_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                publicId,
                requesterId,
                "Database constraint test",
                "Testing PostgreSQL database constraints.",
                category,
                priority,
                status,
                Timestamp.from(CREATED_AT),
                Timestamp.from(CREATED_AT)
        );
    }

    private void insertIdempotencyRecord(
            UUID key,
            Long employeeId,
            Long ticketId
    ) {
        Instant expiresAt =
                CREATED_AT.plusSeconds(RETRY_SECONDS);

        Instant retainUntil =
                expiresAt.plusSeconds(RETENTION_SECONDS);

        jdbcTemplate.update(
                """
                INSERT INTO idempotency_record (
                    idempotency_key,
                    employee_id,
                    payload_hash,
                    ticket_id,
                    created_at,
                    expires_at,
                    metadata_retain_until,
                    retry_window_seconds,
                    metadata_retention_seconds
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                key,
                employeeId,
                "a".repeat(64),
                ticketId,
                Timestamp.from(CREATED_AT),
                Timestamp.from(expiresAt),
                Timestamp.from(retainUntil),
                RETRY_SECONDS,
                RETENTION_SECONDS
        );
    }
}
