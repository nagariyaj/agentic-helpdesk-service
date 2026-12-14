
package com.agentic.helpdesk.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class PostgreSqlMigrationIntegrationTest
        extends PostgreSqlIntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldApplyFlywayMigrationSuccessfully() {
        String version = jdbcTemplate.queryForObject(
                """
                SELECT version
                FROM flyway_schema_history
                WHERE version = '1'
                AND success = TRUE
                """,
                String.class
        );

        assertThat(version).isEqualTo("1");
    }

    @Test
    void shouldCreateAllRequiredTables() {
        Integer tableCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = 'public'
                AND table_name IN (
                    'employee',
                    'role',
                    'employee_role',
                    'ticket',
                    'idempotency_record'
                )
                """,
                Integer.class
        );

        assertThat(tableCount).isEqualTo(5);
    }

    @Test
    void shouldSeedApprovedRoles() {
        Integer roleCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM role
                WHERE name IN (
                    'ROLE_EMPLOYEE',
                    'ROLE_SUPPORT_ENGINEER'
                )
                """,
                Integer.class
        );

        assertThat(roleCount).isEqualTo(2);
    }

    @Test
    void shouldCreateAnnualTicketSequence() {
        Integer sequenceCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM pg_sequences
                WHERE schemaname = 'public'
                AND sequencename = 'ticket_id_seq_2026'
                """,
                Integer.class
        );

        assertThat(sequenceCount).isEqualTo(1);

        Integer futureSequenceCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM pg_sequences
                WHERE schemaname = 'public'
                AND sequencename = 'ticket_id_seq_2027'
                """,
                Integer.class
        );

        assertThat(futureSequenceCount).isEqualTo(1);
    }
}
