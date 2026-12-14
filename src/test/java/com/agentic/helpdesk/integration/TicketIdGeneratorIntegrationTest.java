
package com.agentic.helpdesk.integration;

import com.agentic.helpdesk.ticket.TicketIdGenerationException;
import com.agentic.helpdesk.ticket.TicketIdGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketIdGeneratorIntegrationTest
        extends PostgreSqlIntegrationTestBase {

    private static final String TEST_SEQUENCE =
            "ticket_id_seq_2098";

    @Autowired
    private TicketIdGenerator ticketIdGenerator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUpTestSequence() {
        jdbcTemplate.execute(
                "DROP SEQUENCE IF EXISTS " + TEST_SEQUENCE
        );
    }

    @Test
    void shouldGenerateSequentialTicketIdsUsingPostgreSql() {
        Instant timestamp = Instant.parse("2026-12-14T10:00:00Z");

        String firstId = ticketIdGenerator.generate(timestamp);
        String secondId = ticketIdGenerator.generate(timestamp);

        assertThat(firstId).matches("HD-2026-\\d{6}");
        assertThat(secondId).matches("HD-2026-\\d{6}");

        long firstSequence = Long.parseLong(
                firstId.substring(firstId.lastIndexOf("-") + 1)
        );

        long secondSequence = Long.parseLong(
                secondId.substring(secondId.lastIndexOf("-") + 1)
        );

        assertThat(secondSequence).isEqualTo(firstSequence + 1);
    }

    @Test
    void shouldRejectMissingAnnualSequence() {
        Instant timestamp = Instant.parse("2097-06-15T10:00:00Z");

        assertThatThrownBy(() -> ticketIdGenerator.generate(timestamp))
                .isInstanceOf(TicketIdGenerationException.class)
                .hasMessageContaining("unavailable");
    }

    @Test
    void shouldRejectExhaustedAnnualSequence() {
        jdbcTemplate.execute(
                "CREATE SEQUENCE " + TEST_SEQUENCE
                        + " START WITH 1 INCREMENT BY 1"
                        + " MINVALUE 1 MAXVALUE 2 NO CYCLE"
        );

        Instant timestamp = Instant.parse("2098-06-15T10:00:00Z");

        String firstId = ticketIdGenerator.generate(timestamp);
        String secondId = ticketIdGenerator.generate(timestamp);

        assertThat(firstId).isEqualTo("HD-2098-000001");
        assertThat(secondId).isEqualTo("HD-2098-000002");

        assertThatThrownBy(() -> ticketIdGenerator.generate(timestamp))
                .isInstanceOf(TicketIdGenerationException.class)
                .hasMessageContaining("exhausted");
    }
}
