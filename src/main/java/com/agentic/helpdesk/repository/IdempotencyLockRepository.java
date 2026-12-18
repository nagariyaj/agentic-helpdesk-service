package com.agentic.helpdesk.repository;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.util.UUID;

@Repository
public class IdempotencyLockRepository {

    private static final String ACQUIRE_LOCK_SQL = """
            SELECT pg_advisory_xact_lock(
                hashtextextended(CAST(? AS text), 0)
            )
            """;

    private final JdbcTemplate jdbcTemplate;

    public IdempotencyLockRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void acquire(UUID idempotencyKey) {

        if (idempotencyKey == null) {
            throw new IllegalArgumentException(
                    "Idempotency key must not be null");
        }

        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement =
                         connection.prepareStatement(ACQUIRE_LOCK_SQL)) {

                statement.setString(1, idempotencyKey.toString());
                statement.execute();
            }

            return null;
        });
    }
}