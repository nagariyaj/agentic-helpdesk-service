# Independent Code Review

## Review Scope and Approach

This review independently checked the implemented Helpdesk Service against the project requirements and architecture, with emphasis on authorization, payload canonicalization, annual ticket sequences, idempotency concurrency and lifecycle behavior, cleanup, and CI packaging.

The source, migrations, tests, and CI workflow were reviewed directly. Verification evidence includes unit tests, PostgreSQL Testcontainers integration tests, a local Maven `clean verify` run, and the GitHub Actions run following the final review-fix commit.

Seven implementation/test findings were identified and resolved. Finding 3 was a conditional operational risk, because the 2027 sequence was required only if tickets were created in 2027; it was proactively addressed with a migration.

## Findings and Resolutions

### 1. Missing service-level authorization in ticket creation

- **Severity:** Medium
- **Problem identified:** Ticket creation could rely only on HTTP filter authorization, allowing a direct or otherwise reused service call to reach ticket creation without the approved creation roles.
- **Root cause:** The controller/service boundary did not independently validate that the authenticated principal had `ROLE_EMPLOYEE` or `ROLE_SUPPORT_ENGINEER`.
- **Resolution implemented:** `TicketCreationService` now checks the authenticated principal and creation-role authorities before invoking the transaction service. Anonymous, unauthenticated, and unsupported-role callers are rejected with `AccessDeniedException`.
- **Verification or test evidence:** `TicketCreationServiceTest` verifies support engineers are allowed and unsupported roles do not interact with the transaction or recovery services. `TicketControllerIntegrationTest` also exercises the HTTP authorization path.

### 2. Payload hash format did not match the architecture specification

- **Severity:** Medium
- **Problem identified:** Payload hashing used a binary four-byte, big-endian length prefix, while the approved architecture specifies ASCII decimal byte lengths followed by `:`.
- **Root cause:** `TicketPayloadHasher` and its canonical serialization did not implement the documented length-prefixed UTF-8 format.
- **Resolution implemented:** `TicketPayloadHasher` now length-prefixes each UTF-8 field as an ASCII decimal byte count followed by `:`, hashes in fixed field order, and stores the resulting 64-character hexadecimal SHA-256 digest.
- **Verification or test evidence:** `TicketPayloadHasherTest` covers same/different and normalized payloads, delimiter-like values, and approved ASCII and Unicode hash vectors. The database migration and constraint in `V1__create_helpdesk_schema.sql` require exactly 64 lowercase hexadecimal characters.

### 3. Annual ticket ID sequence migration missing for 2027

- **Severity:** Medium
- **Problem identified:** **Conditional operational risk.** The 2026 sequence was present, but no 2027 sequence migration existed. This would affect ticket creation in 2027, where the annual sequence would otherwise be unavailable.
- **Root cause:** Annual sequences were managed by explicit migrations and no 2027 migration had been added.
- **Resolution implemented:** `V2__create_ticket_id_seq_2027.sql` creates `ticket_id_seq_2027` with a start of 1, increment of 1, maximum of 999999, and no cycle.
- **Verification or test evidence:** `PostgreSqlMigrationIntegrationTest` asserts that both `ticket_id_seq_2026` and `ticket_id_seq_2027` exist after Flyway applies the migrations. `TicketIdGeneratorIntegrationTest` separately confirms PostgreSQL sequence allocation and missing/exhausted sequence handling.

### 4. Missing concurrent idempotency conflict and replay test coverage

- **Severity:** Medium
- **Problem identified:** Concurrent behavior needed direct coverage for matching replay, changed payload, and changed employee cases.
- **Root cause:** Unit coverage existed for lifecycle decisions, but the simultaneous database-transaction behavior was not sufficiently exercised.
- **Resolution implemented:** Concurrent winner/loser tests now coordinate two requests with latches and verify one ticket, replay status, payload conflicts, employee conflicts, and preservation of the original `Location` header.
- **Verification or test evidence:** `TicketCreationTransactionIntegrationTest` covers identical-key replay and 201/409 outcomes for different payloads and employees. `TicketControllerIntegrationTest` verifies concurrent HTTP replay returns `200` and the original ticket `Location`. A local `clean verify` run passed these PostgreSQL integration tests.

### 5. Fractional-second idempotency durations were accepted

- **Severity:** Low
- **Problem identified:** Configuration could accept durations with fractional seconds even though persisted retry and retention values are represented and constrained as whole seconds.
- **Root cause:** The `Duration` property setters did not validate `Duration#getNano()` or reject negative/zero values.
- **Resolution implemented:** `IdempotencyProperties` rejects null, zero, negative, and fractional durations for both retry and metadata-retention properties, with property-specific messages.
- **Verification or test evidence:** `IdempotencyPropertiesTest` verifies positive whole-second values are accepted and both fractional values are rejected. The database constraints in `V1__create_helpdesk_schema.sql` also require positive `retry_window_seconds` and `metadata_retention_seconds`.

### 6. Unsupported authenticated roles incorrectly resulted in 401 instead of 403

- **Severity:** Low
- **Problem identified:** An authenticated user with an unsupported role could receive `401` instead of `403`.
- **Root cause:** The authentication and authorization failure paths needed to distinguish unsupported roles from missing or invalid credentials.
- **Resolution implemented:** `HelpdeskUserDetailsService` loads the employee and adds only supported persisted authorities: `ROLE_EMPLOYEE` and `ROLE_SUPPORT_ENGINEER`. An authenticated user whose account has only `ROLE_ADMIN` therefore authenticates successfully but has no supported authority. `SecurityConfig` then routes the authorization failure to `JsonAccessDeniedHandler`, producing the standardized `403 Forbidden` envelope. Missing or invalid credentials instead remain authentication failures and use `401 Unauthorized`.
- **Verification or test evidence:** `SecurityConfigTest` verifies unsupported `ROLE_ADMIN` users receive `403`. `TicketControllerIntegrationTest` verifies the same result for an authenticated unsupported-role employee.

### 7. Idempotency metadata cleanup was unbounded

- **Severity:** Low
- **Problem identified:** Cleanup could attempt to delete every expired idempotency record in one operation, creating an unbounded transaction and lock/load risk.
- **Root cause:** The repository delete query had no batch limit.
- **Resolution implemented:** The native cleanup query now selects eligible records ordered by retention deadline and limits each delete batch to 100, and `IdempotencyMetadataCleanupService` invokes that bounded operation per scheduled run.
- **Verification or test evidence:** `IdempotencyMetadataCleanupIntegrationTest` creates 101 eligible records and verifies 100 are deleted on the first call and one on the second. It also verifies retained metadata and tickets are not prematurely deleted.

### 8. CI workflow tested the application but did not verify packaging

- **Severity:** Low
- **Problem identified:** CI stopped at Maven `test`, so it did not execute the Maven lifecycle that verifies and repackages the Spring Boot application.
- **Root cause:** The workflow command was `clean test` rather than a lifecycle through `verify`.
- **Resolution implemented:** `.github/workflows/ci.yml` now uses `clean verify`, which runs tests and continues through Maven package/repackage verification.
- **Verification or test evidence:** The local `clean verify` run passed 138 tests with zero failures/errors/skips and produced a repackaged `target/helpdesk-service-0.0.1-SNAPSHOT.jar`. GitHub Actions passed after the final review-fix commit `d734f57`.

## Overall Review Outcome

Seven implementation/test findings are addressed by source changes or migrations, with relevant unit and PostgreSQL integration coverage. The 2027 migration proactively resolves the conditional annual-sequence risk. The project passed local Maven verification, including the Spring Boot executable JAR package step, and GitHub Actions passed after the final review-fix commit.

## Remaining Limitations

- No packaging smoke test starts the built JAR or performs an HTTP readiness check. Repackaging is verified, but runtime startup is not.
- Annual sequences remain explicit operational assets: the confirmed 2027 migration covers 2027, but every later year requires a corresponding migration before its first ticket. This is an operational scheduling risk rather than a confirmed defect for 2027.