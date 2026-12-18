package com.agentic.helpdesk.repository;

import com.agentic.helpdesk.ticket.TicketIdGenerationException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;

@Repository
public class TicketIdSequenceRepository {

    private final JdbcTemplate jdbcTemplate;

    public TicketIdSequenceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long nextValue(int year) {
        if (year < 0 || year > 9999) {
            throw new IllegalArgumentException("Invalid ticket ID year");
        }

        String sequenceName = "ticket_id_seq_" + year;

        try {
            Long value = jdbcTemplate.queryForObject(
                    "SELECT nextval(CAST(? AS regclass))",
                    Long.class,
                    sequenceName
            );

            if (value == null) {
                throw new IllegalStateException(
                        "Ticket ID sequence returned no value");
            }

            return value;

        } catch (DataAccessException exception) {
            String sqlState = findSqlState(exception);

            if ("42P01".equals(sqlState)) {
                throw new TicketIdGenerationException(
                        "Annual ticket ID sequence is unavailable",
                        exception);
            }

            if ("2200H".equals(sqlState)) {
                throw new TicketIdGenerationException(
                        "Annual ticket ID sequence is exhausted",
                        exception);
            }

            throw exception;
        }
    }

    private String findSqlState(Throwable throwable) {
        Throwable current = throwable;

        while (current != null) {
            if (current instanceof SQLException sqlException) {
                return sqlException.getSQLState();
            }

            current = current.getCause();
        }

        return null;
    }
}