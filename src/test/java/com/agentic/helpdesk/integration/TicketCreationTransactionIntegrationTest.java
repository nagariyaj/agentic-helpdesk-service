
package com.agentic.helpdesk.integration;

import com.agentic.helpdesk.api.dto.CreateTicketRequest;
import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.EmployeeRole;
import com.agentic.helpdesk.entity.Role;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.repository.EmployeeRoleRepository;
import com.agentic.helpdesk.repository.RoleRepository;
import com.agentic.helpdesk.ticket.TicketCreationResult;
import com.agentic.helpdesk.ticket.TicketCreationService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.springframework.dao.DataIntegrityViolationException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketCreationTransactionIntegrationTest
        extends PostgreSqlIntegrationTestBase {

    @Autowired
    private TicketCreationService ticketCreationService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private EmployeeRoleRepository employeeRoleRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Employee employee;
    private Employee anotherEmployee;

    @BeforeEach
    void setUp() {
        employee = createEmployee("employee-" + UUID.randomUUID());
        anotherEmployee = createEmployee("employee-" + UUID.randomUUID());

        authenticate(employee.getUsername());
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldPersistTicketAndIdempotencyRecordAtomically() {
        UUID key = UUID.randomUUID();

        TicketCreationResult result =
                ticketCreationService.create(validRequest(), key);

        assertThat(result.replayed()).isFalse();
        assertThat(result.ticket().ticketId())
                .matches("HD-2026-\\d{6}");
        assertThat(result.ticket().status()).isEqualTo("OPEN");

        Integer recordCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_record
                WHERE idempotency_key = ?
                """,
                Integer.class,
                key
        );

        Integer ticketCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM ticket t
                JOIN idempotency_record r ON r.ticket_id = t.id
                WHERE r.idempotency_key = ?
                """,
                Integer.class,
                key
        );

        assertThat(recordCount).isEqualTo(1);
        assertThat(ticketCount).isEqualTo(1);
    }

    @Test
    void shouldPersistEqualCreationAndUpdateTimestamps() {
        UUID key = UUID.randomUUID();

        TicketCreationResult result =
                ticketCreationService.create(validRequest(), key);

        assertThat(result.ticket().createdAt()).isNotNull();
        assertThat(result.ticket().updatedAt())
                .isEqualTo(result.ticket().createdAt());

        java.sql.Timestamp persistedCreatedAt = jdbcTemplate.queryForObject(
                "SELECT created_at FROM ticket WHERE ticket_id = ?",
                java.sql.Timestamp.class,
                result.ticket().ticketId()
        );
        java.sql.Timestamp persistedUpdatedAt = jdbcTemplate.queryForObject(
                "SELECT updated_at FROM ticket WHERE ticket_id = ?",
                java.sql.Timestamp.class,
                result.ticket().ticketId()
        );

        assertThat(persistedCreatedAt.toInstant())
                .satisfies(persisted -> assertThat(
                        java.time.Duration.between(
                                persisted, result.ticket().createdAt()
                        ).abs()
                ).isLessThanOrEqualTo(java.time.Duration.ofNanos(1_000)));
        assertThat(persistedUpdatedAt.toInstant())
                .satisfies(persisted -> assertThat(
                        java.time.Duration.between(
                                persisted, result.ticket().updatedAt()
                        ).abs()
                ).isLessThanOrEqualTo(java.time.Duration.ofNanos(1_000)));
    }

    @Test
    void shouldReturnOriginalTicketForMatchingRetry() {
        UUID key = UUID.randomUUID();

        TicketCreationResult first =
                ticketCreationService.create(validRequest(), key);

        TicketCreationResult retry =
                ticketCreationService.create(validRequest(), key);

        assertThat(first.replayed()).isFalse();
        assertThat(retry.replayed()).isTrue();

        assertThat(retry.ticket().ticketId())
                .isEqualTo(first.ticket().ticketId());

        Integer recordCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_record
                WHERE idempotency_key = ?
                """,
                Integer.class,
                key
        );

        assertThat(recordCount).isEqualTo(1);
    }

    @Test
    void shouldRejectDifferentPayloadForSameKey() {
        UUID key = UUID.randomUUID();

        ticketCreationService.create(validRequest(), key);

        CreateTicketRequest differentRequest =
                new CreateTicketRequest(
                        "Different subject",
                        "Different description",
                        "SOFTWARE",
                        "HIGH"
                );

        assertThatThrownBy(() ->
                ticketCreationService.create(differentRequest, key)
        )
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception ->
                        assertThat(
                                ((ResponseStatusException) exception)
                                        .getStatusCode().value()
                        ).isEqualTo(409)
                );

        Integer recordCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_record
                WHERE idempotency_key = ?
                """,
                Integer.class,
                key
        );

        assertThat(recordCount).isEqualTo(1);
    }

    @Test
    void shouldRejectAnotherEmployeeReusingSameKey() {
        UUID key = UUID.randomUUID();

        ticketCreationService.create(validRequest(), key);

        authenticate(anotherEmployee.getUsername());

        assertThatThrownBy(() ->
                ticketCreationService.create(validRequest(), key)
        )
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception ->
                        assertThat(
                                ((ResponseStatusException) exception)
                                        .getStatusCode().value()
                        ).isEqualTo(409)
                );
    }

    @Test
    void concurrentRequestsWithSameKeyAndDifferentPayloadShouldConflict()
            throws Exception {
        UUID key = UUID.randomUUID();
        CreateTicketRequest differentRequest = new CreateTicketRequest(
                "Different subject",
                "Different description",
                "SOFTWARE",
                "HIGH"
        );

        List<Integer> statuses = runConcurrentCreations(
                key,
                employee.getUsername(),
                validRequest(),
                employee.getUsername(),
                differentRequest
        );

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertSingleTicketForKey(key);
    }

    @Test
    void concurrentRequestsWithSameKeyFromDifferentEmployeesShouldConflict()
            throws Exception {
        UUID key = UUID.randomUUID();

        List<Integer> statuses = runConcurrentCreations(
                key,
                employee.getUsername(),
                validRequest(),
                anotherEmployee.getUsername(),
                validRequest()
        );

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertSingleTicketForKey(key);
    }

    @Test
    void concurrentRequestsWithSameKeyShouldCreateOnlyOneTicket()
            throws Exception {

        UUID key = UUID.randomUUID();
        String username = employee.getUsername();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<TicketCreationResult> first = executor.submit(() -> {
                authenticate(username);
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Timed out waiting to start first request"
                    );
                }

                try {
                    return ticketCreationService.create(validRequest(), key);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });

            Future<TicketCreationResult> second = executor.submit(() -> {
                authenticate(username);
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Timed out waiting to start second request"
                    );
                }

                try {
                    return ticketCreationService.create(validRequest(), key);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();

            start.countDown();

            TicketCreationResult firstResult =
                    first.get(30, TimeUnit.SECONDS);

            TicketCreationResult secondResult =
                    second.get(30, TimeUnit.SECONDS);

            assertThat(firstResult.ticket().ticketId())
                    .isEqualTo(secondResult.ticket().ticketId());

            assertThat(List.of(
                    firstResult.replayed(),
                    secondResult.replayed()
            )).containsExactlyInAnyOrder(false, true);

            Integer recordCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM idempotency_record
                    WHERE idempotency_key = ?
                    """,
                    Integer.class,
                    key
            );

            Integer ticketCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM ticket t
                    JOIN idempotency_record r ON r.ticket_id = t.id
                    WHERE r.idempotency_key = ?
                    """,
                    Integer.class,
                    key
            );

            assertThat(recordCount).isEqualTo(1);
            assertThat(ticketCount).isEqualTo(1);

        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private List<Integer> runConcurrentCreations(
            UUID key,
            String firstUsername,
            CreateTicketRequest firstRequest,
            String secondUsername,
            CreateTicketRequest secondRequest
    ) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = submitConcurrentCreation(
                    executor, key, firstUsername, firstRequest, ready, start
            );
            Future<Integer> second = submitConcurrentCreation(
                    executor, key, secondUsername, secondRequest, ready, start
            );

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            return List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            );
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private Future<Integer> submitConcurrentCreation(
            ExecutorService executor,
            UUID key,
            String username,
            CreateTicketRequest request,
            CountDownLatch ready,
            CountDownLatch start
    ) {
        return executor.submit(() -> {
            authenticate(username);
            ready.countDown();

            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException(
                        "Timed out waiting to start concurrent request"
                );
            }

            try {
                TicketCreationResult result =
                        ticketCreationService.create(request, key);
                return result.replayed() ? 200 : 201;
            } catch (ResponseStatusException exception) {
                return exception.getStatusCode().value();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    private void assertSingleTicketForKey(UUID key) {
        Integer recordCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM idempotency_record WHERE idempotency_key = ?",
                Integer.class,
                key
        );
        Integer ticketCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM ticket t
                JOIN idempotency_record r ON r.ticket_id = t.id
                WHERE r.idempotency_key = ?
                """,
                Integer.class,
                key
        );

        assertThat(recordCount).isEqualTo(1);
        assertThat(ticketCount).isEqualTo(1);
    }

    private Employee createEmployee(String username) {
        Employee savedEmployee = employeeRepository.saveAndFlush(
                new Employee(
                        username,
                        "PUBLIC-" + UUID.randomUUID(),
                        "test-password-hash",
                        true,
                        Instant.now()
                )
        );

        Role employeeRole = roleRepository.findByName("ROLE_EMPLOYEE")
                .orElseThrow(() -> new IllegalStateException(
                        "ROLE_EMPLOYEE was not seeded"
                ));
        employeeRoleRepository.saveAndFlush(
                new EmployeeRole(savedEmployee, employeeRole)
        );

        return savedEmployee;
    }

    private void authenticate(String username) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        username,
                        "not-used",
                        List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))
                )
        );
    }

    private CreateTicketRequest validRequest() {
        return new CreateTicketRequest(
                "Cannot access application",
                "Application access is failing for my account.",
                "ACCESS_MANAGEMENT",
                "HIGH"
        );
    }

    @Test
    void shouldRollbackTicketWhenIdempotencyRecordInsertFails() {
        UUID key = UUID.randomUUID();

        Integer ticketsBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ticket WHERE requester_id = ?",
                Integer.class,
                employee.getId()
        );

        String functionName = "test_reject_idempotency_insert";
        String triggerName = "test_reject_idempotency_insert_trigger";

        try {
            jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION public.test_reject_idempotency_insert()
                RETURNS trigger
                LANGUAGE plpgsql
                AS $$
                BEGIN
                    RAISE EXCEPTION 'Forced idempotency insert failure'
                        USING ERRCODE = '23514';
                END;
                $$
                """);

            jdbcTemplate.execute("""
                CREATE TRIGGER test_reject_idempotency_insert_trigger
                BEFORE INSERT ON idempotency_record
                FOR EACH ROW
                EXECUTE FUNCTION public.test_reject_idempotency_insert()
                """);

            assertThatThrownBy(() ->
                    ticketCreationService.create(validRequest(), key)
            ).isInstanceOf(DataIntegrityViolationException.class);

        } finally {
            jdbcTemplate.execute(
                    "DROP TRIGGER IF EXISTS " + triggerName
                            + " ON idempotency_record"
            );

            jdbcTemplate.execute(
                    "DROP FUNCTION IF EXISTS public." + functionName + "()"
            );
        }

        Integer ticketsAfter = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ticket WHERE requester_id = ?",
                Integer.class,
                employee.getId()
        );

        Integer recordsAfter = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_record
                WHERE idempotency_key = ?
                """,
                Integer.class,
                key
        );

        assertThat(ticketsAfter).isEqualTo(ticketsBefore);
        assertThat(recordsAfter).isZero();
    }
}
