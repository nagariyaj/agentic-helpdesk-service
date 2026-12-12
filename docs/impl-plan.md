# Agentic IT Helpdesk - Implementation Plan

## 1. Purpose

This plan implements KAN-5 under the approved requirements and architecture. It defines dependency-ordered work without introducing a new business requirement.

Source documents:

- `docs/requirements.md`
- `docs/architecture.md`
- `docs/design-review.md`

## 2. Implementation Assumptions

- Maven, Java 25, Spring Boot 4, PostgreSQL, JPA, Spring Security, Validation, and Actuator remain the base stack.
- Implementation begins only after all human-approval items in this plan are resolved.
- Production credentials and HTTPS/TLS configuration remain external.
- Each task includes unit or integration verification appropriate to the implementation.

## 3. Priority Definitions

- **P0:** Required for a safe, functional MVP and must precede functional completion.
- **P1:** Required for the complete approved behavior or reliable operations.
- **P2:** Recommended for maintainability and CI quality.

## Phase 1: Project Dependencies and Database Migrations

### IMP-001: Add migration and test dependencies

- **Priority:** P0
- **Dependencies:** None
- **Description:** Add the approved schema migration dependency (Flyway or Liquibase) and PostgreSQL Testcontainers test dependencies if not already present. Use the existing Spring Boot 4 and Java 25 setup.
- **Expected files/packages:** `pom.xml`, Maven test configuration, test profile configuration
- **Acceptance criteria:**
  - Exactly one migration framework is configured.
  - PostgreSQL Testcontainers dependencies are available only for tests.
  - No application source behavior changes as part of dependency setup.

**Human approval:** Required for the choice between Flyway and Liquibase.

### IMP-002: Define migration conventions and baseline

- **Priority:** P0
- **Dependencies:** IMP-001
- **Description:** Create the migration structure and baseline migration ownership rules. Configure migration startup and `spring.jpa.hibernate.ddl-auto=validate` for test and production.
- **Expected files/packages:** `src/main/resources/db/migration` or Liquibase equivalent, `application-test.properties`, `application-prod.properties`
- **Acceptance criteria:**
  - Migrations own all schema changes.
  - `create`, `create-drop`, and `update` DDL modes are not used.
  - A baseline migration starts successfully in PostgreSQL Testcontainers.

**Human approval:** Required for production migration ownership and deployment process.

### IMP-002A: Implement `IdempotencyProperties`

- **Priority:** P0
- **Dependencies:** IMP-001
- **Description:** Add typed, validated idempotency configuration for the 24-hour retry window and 30-day metadata retention after `expiresAt`, with environment-specific overrides.
- **Expected files/packages:** `config/IdempotencyProperties`, `application.properties`, test and environment configuration
- **Acceptance criteria:**
  - Retry-window default is 24 hours.
  - Metadata-retention default is 30 days after `expiresAt`.
  - Both values are configurable externally.
  - Invalid, zero, or negative durations fail fast.
  - Effective per-record retry and retention values are persisted when a ticket is created.

**Human approval:** Required for allowed duration ranges and environment secret/configuration ownership.

### IMP-003: Add baseline PostgreSQL sequences

- **Priority:** P0
- **Dependencies:** IMP-002
- **Description:** Add migration-owned annual sequences for the current and planned supported years. Set `MAXVALUE 999999` and document sequence naming.
- **Expected files/packages:** Migration resources
- **Acceptance criteria:**
  - Each supported year has a migration-created sequence.
  - Sequence values cannot exceed 999999.
  - No application runtime DDL creates sequences.

**Human approval:** Required for the supported-year migration set.

## Phase 2: Entities, Repositories, and PostgreSQL Constraints

### IMP-004: Implement employee and role persistence

- **Priority:** P0
- **Dependencies:** IMP-002
- **Description:** Create Employee, Role, and employee-role join persistence using BCrypt password storage and `ROLE_` role names.
- **Expected files/packages:** `domain`, `repository`, migration resources
- **Acceptance criteria:**
  - Username and public requester identifier are unique.
  - Password field stores only BCrypt hashes.
  - Role names are unique and follow `ROLE_`.

**Human approval:** Required for the exact public requester identifier format and generation policy.

### IMP-005: Create employee-role join constraints

- **Priority:** P0
- **Dependencies:** IMP-004
- **Description:** Define the employee-role join table with composite primary key `(employee_id, role_id)` and both foreign keys.
- **Expected files/packages:** Migration resources, JPA role mappings
- **Acceptance criteria:**
  - Duplicate employee-role pairs are rejected.
  - Orphan employee or role references are rejected.
  - Spring authorities load correctly from persisted roles.

### IMP-006: Implement ticket entity and constraints

- **Priority:** P0
- **Dependencies:** IMP-004
- **Description:** Implement the Ticket JPA entity and migration constraints for status, category, priority, lengths, public ticket ID format, timestamps, and requester ownership.
- **Expected files/packages:** `domain/Ticket`, `ticket/TicketCategory`, `ticket/TicketPriority`, `ticket/TicketStatus`, `repository/TicketRepository`
- **Acceptance criteria:**
  - Internal ID and public ID are separate.
  - Public ID is unique and immutable.
  - Category, priority, and status database checks match approved values.
  - Subject and description constraints enforce 1-100 and 1-2000 characters.
  - `updatedAt >= createdAt`.

**Human approval:** Required for the exact employee public ID/requesterId format and its immutability.

### IMP-007: Implement idempotency entity and ownership constraints

- **Priority:** P0
- **Dependencies:** IMP-004, IMP-006
- **Description:** Create the IdempotencyRecord entity with globally unique key, payload hash, employee ownership, ticket reference, UTC timestamps, and effective retention durations.
- **Expected files/packages:** `domain/IdempotencyRecord`, `idempotency`, `repository/IdempotencyRecordRepository`
- **Acceptance criteria:**
  - `idempotency_key` is globally unique.
  - `ticket_id` is non-null and unique.
  - Employee and ticket requester match through a composite foreign key.
  - Payload hash is exactly 64 lowercase hexadecimal characters.
  - `expiresAt` and `metadataRetainUntil` are persisted in the same transaction.

### IMP-008: Add required indexes

- **Priority:** P1
- **Dependencies:** IMP-006, IMP-007
- **Description:** Add only the indexes required by current MVP access and cleanup paths.
- **Expected files/packages:** Migration resources
- **Acceptance criteria:**
  - Unique public ticket index exists.
  - Ticket requester/creation index supports ownership retrieval.
  - `metadata_retain_until` index supports cleanup.
  - No unnecessary future-workflow indexes are introduced.

## Phase 3: Authentication and Authorization

### IMP-009: Implement database-backed HTTP Basic security

- **Priority:** P0
- **Dependencies:** IMP-004, IMP-005
- **Description:** Configure Spring Security HTTP Basic authentication, PostgreSQL-backed user details, BCrypt verification, and role loading.
- **Expected files/packages:** `config/SecurityConfig`, `security/HelpdeskUserDetailsService`
- **Acceptance criteria:**
  - Missing or invalid credentials produce `401`.
  - BCrypt passwords are verified successfully.
  - Only `ROLE_EMPLOYEE` and `ROLE_SUPPORT_ENGINEER` receive creation/retrieval access.

**Human approval:** Required for HTTPS deployment/TLS termination details.

### IMP-010: Implement API and service authorization

- **Priority:** P0
- **Dependencies:** IMP-009
- **Description:** Add endpoint authentication and service-level employee/support-engineer authorization and ticket ownership checks.
- **Expected files/packages:** `security/TicketAccessPolicy`, `ticket/TicketService`, `config/SecurityConfig`
- **Acceptance criteria:**
  - Both approved roles may create tickets.
  - Employees retrieve only their own tickets.
  - Support engineers retrieve cross-employee tickets.
  - Inaccessible existing tickets are not disclosed and return `404`.

### IMP-011: Implement custom security responses and HTTPS enforcement

- **Priority:** P0
- **Dependencies:** IMP-009
- **Description:** Implement custom `AuthenticationEntryPoint`, `AccessDeniedHandler`, and a plain-HTTP protocol filter. Configure trusted reverse-proxy networks and forwarded HTTPS handling.
- **Expected files/packages:** `config/SecurityConfig`, `security`, `config/WebConfig`
- **Acceptance criteria:**
  - `401`, `403`, and `426` use the standardized JSON envelope.
  - Plain HTTP is rejected before Basic Authentication.
  - Credential-bearing requests are not redirected.
  - Forwarded HTTPS is accepted only from explicitly trusted proxy networks.

**Human approval:** Required for proxy network allowlist and TLS termination location.

## Phase 4: Ticket Creation and Validation

### IMP-012: Implement DTO validation and normalization

- **Priority:** P0
- **Dependencies:** IMP-006
- **Description:** Add create-ticket request and response DTOs, enum parsing, case-insensitive categories/priorities, trimming, length validation, UUID headers, and unknown-field rejection.
- **Expected files/packages:** `api/dto`, `api/TicketController`, `ticket/TicketMapper`
- **Acceptance criteria:**
  - Subject and description are trimmed and validated after trimming.
  - Categories/priorities accept approved values only and normalize uppercase.
  - Missing or malformed idempotency keys return `400`.
  - Unknown fields and malformed JSON return `400`.
  - All applicable field errors are returned together.

## Phase 5: Idempotency, Concurrency, and Ticket ID Generation

### IMP-013A: Define atomic create and idempotency concurrency contract

- **Priority:** P0
- **Dependencies:** IMP-006, IMP-007, IMP-010, IMP-012
- **Description:** Define the coordinated transaction sequence and winner/loser recovery contract before implementation: ticket insert, idempotency insert, unique-key conflict, rollback, separate loser read, and `200`/`409` resolution.
- **Expected files/packages:** `ticket/TicketService`, `idempotency/IdempotencyService`, repository interfaces, package/design documentation
- **Acceptance criteria:**
  - One ticket and one idempotency record commit atomically.
  - Loser recovery cannot insert or allocate a ticket again.
  - Matching same-employee payload returns `200`; conflicts and expiry return `409`.
  - Transaction and isolation behavior is documented before implementation.

### IMP-014: Implement canonical payload hashing

- **Priority:** P0
- **Dependencies:** IMP-012
- **Description:** Implement fixed-order, length-prefixed UTF-8 canonicalization and SHA-256 hashing for subject, description, category, and priority.
- **Expected files/packages:** `idempotency/IdempotencyPayloadHash`
- **Acceptance criteria:**
  - Hash uses fixed field order and UTF-8 byte lengths.
  - ASCII and Unicode test vectors match approved digests.
  - Raw request payload is never stored for comparison.

### IMP-015: Implement idempotency key lifecycle

- **Priority:** P0
- **Dependencies:** IMP-002A, IMP-007, IMP-013A, IMP-014
- **Description:** Implement global key lookup, ownership checks, payload comparison, `expiresAt`, strict expiry boundary, and effective configured retention persistence.
- **Expected files/packages:** `idempotency/IdempotencyService`, `idempotency/IdempotencyState`, `config/IdempotencyProperties`
- **Acceptance criteria:**
  - Matching same-employee retry before expiry returns `200`.
  - Same-key payload conflict or cross-employee reuse returns `409`.
  - Exactly at expiry returns `409`.
  - Historical records preserve effective retry/retention values.

### IMP-016: Implement concurrent winner/loser resolution

- **Priority:** P0
- **Dependencies:** IMP-007, IMP-013A, IMP-014, IMP-015
- **Description:** Add database-constraint-based concurrency handling. Roll back the losing transaction and resolve the committed record in a separate bounded read transaction.
- **Expected files/packages:** `idempotency`, `ticket/TicketService`, repositories
- **Acceptance criteria:**
  - Exactly one ticket is committed for a new global key.
  - Matching loser returns `200` and the original Location header.
  - Conflicting employee/payload loser returns `409`.
  - Loser performs no duplicate ticket insert or public-ID allocation.

### IMP-018: Implement PostgreSQL annual ticket ID generation

- **Priority:** P0
- **Dependencies:** IMP-006, IMP-003
- **Description:** Allocate a sequence number atomically, format `HD-YYYY-NNNNNN`, and enforce the unique public ticket constraint.
- **Expected files/packages:** `ticket/TicketIdGenerator`, repositories
- **Acceptance criteria:**
  - IDs use migration-created current-year sequences.
  - IDs remain within six digits and the annual maximum.
  - Missing future-year sequences return `503`.
  - Sequence overflow does not generate an invalid ID.

**Human approval:** Required for sequence-capacity operations and overflow response process.

### IMP-013: Implement ticket creation service

- **Priority:** P0
- **Dependencies:** IMP-006, IMP-007, IMP-010, IMP-012, IMP-013A, IMP-014, IMP-015, IMP-016, IMP-018
- **Description:** Implement normalized ticket creation with authenticated requester ownership, initial `OPEN` status, backend timestamps, and atomic ticket/idempotency persistence.
- **Expected files/packages:** `ticket/TicketService`, `ticket/TicketMapper`, repositories
- **Acceptance criteria:**
  - Employee identity comes only from `SecurityContext`.
  - Initial status is always `OPEN`.
  - `createdAt` and initial `updatedAt` are equal UTC timestamps.
  - Ticket and idempotency data commit or roll back together.

### IMP-017: Implement scheduled metadata cleanup

- **Priority:** P1
- **Dependencies:** IMP-007, IMP-015
- **Description:** Implement a scheduled bounded cleanup that deletes only records with `metadata_retain_until <= now()`.
- **Expected files/packages:** Scheduling package, `idempotency/IdempotencyRecordRepository`
- **Acceptance criteria:**
  - No record is deleted before its metadata retention timestamp.
  - Purged records may be treated as new.
  - Cleanup never deletes by `expiresAt` alone.

**Human approval:** Required for cleanup schedule and operational retention monitoring.

## Phase 6: Ticket Retrieval and Error Handling

### IMP-019: Implement ticket retrieval

- **Priority:** P0
- **Dependencies:** IMP-006, IMP-010
- **Description:** Implement authenticated `GET /api/v1/tickets/{ticketId}` with public-ID format validation and ownership/service authorization.
- **Expected files/packages:** `api/TicketController`, `ticket/TicketService`
- **Acceptance criteria:**
  - Employee own-ticket retrieval returns `200`.
  - Support engineer cross-employee retrieval returns `200`.
  - Malformed ID returns `400`.
  - Valid-format missing or inaccessible ID returns `404`.

### IMP-020: Implement global exception handling

- **Priority:** P0
- **Dependencies:** IMP-012, IMP-013, IMP-015, IMP-019
- **Description:** Implement a global handler and error DTO for validation, auth, not-found, conflict, plain HTTP, database, and unexpected failures.
- **Expected files/packages:** `api/exception/GlobalExceptionHandler`, `api/dto/ErrorResponse`
- **Acceptance criteria:**
  - Required JSON fields are consistently returned.
  - All applicable field errors are aggregated.
  - Internal details and stack traces are not exposed.
  - Approved status mappings return `400/401/403/404/409/426/500/503`.

## Phase 7: Integration, Security, and Concurrency Testing

### IMP-021: Add unit test coverage

- **Priority:** P0
- **Dependencies:** IMP-012, IMP-014, IMP-015
- **Description:** Add unit tests for normalization, validation, enums, canonical hashes, expiry boundaries, ticket-ID format, and authorization policy.
- **Expected files/packages:** `src/test/java/com/agentic/helpdesk`
- **Acceptance criteria:**
  - Approved ASCII and Unicode hash vectors pass.
  - Expiry uses strict `currentTime < expiresAt`.
  - No test relies on external databases.

### IMP-022: Add PostgreSQL integration tests

- **Priority:** P0
- **Dependencies:** IMP-001, IMP-002, IMP-004 through IMP-008
- **Description:** Add PostgreSQL Testcontainers tests for constraints, migrations, sequences, indexes, foreign keys, and cleanup.
- **Expected files/packages:** `src/test/java/com/agentic/helpdesk`, Testcontainers test profile
- **Acceptance criteria:**
  - Duplicate public IDs, keys, usernames, and requester IDs are rejected.
  - Composite foreign key enforces employee/requester equality.
  - Unique `(ticket.id, ticket.requester_id)` key exists and supports the composite ownership foreign key.
  - Migration startup and `ddl-auto=validate` succeed.
  - Missing future-year sequences return `503` and no runtime sequence DDL is executed.
  - Sequence overflow cannot create an invalid public ID.
  - Sequence rollback leaves only accepted gap behavior and concurrent allocations remain unique.

### IMP-023: Add API and security tests

- **Priority:** P0
- **Dependencies:** IMP-009 through IMP-020
- **Description:** Test create/retrieve HTTP behavior, standardized errors, ownership, roles, Basic Authentication, HTTPS/proxy handling, and Location headers.
- **Expected files/packages:** `src/test/java/com/agentic/helpdesk`
- **Acceptance criteria:**
  - Approved status codes and JSON shape pass.
  - Employee and support-engineer authorization pass.
  - Plain HTTP returns `426` and credential-bearing requests are not redirected.
  - Missing/invalid authentication returns `401` with the standardized JSON envelope.
  - Insufficient role returns `403` with the standardized JSON envelope.
  - Plain HTTP returns `426` with the standardized JSON envelope before Basic Authentication.

### IMP-024: Add concurrency and rollback tests

- **Priority:** P0
- **Dependencies:** IMP-013, IMP-015, IMP-016, IMP-022
- **Description:** Add concurrent matching/conflicting idempotency tests and transaction rollback tests using PostgreSQL.
- **Expected files/packages:** `src/test/java/com/agentic/helpdesk`
- **Acceptance criteria:**
  - Concurrent identical keys create exactly one ticket.
  - Losing matching request returns `200` with original Location.
  - Different employee/payload returns `409`.
  - Failed transactions roll back ticket and idempotency records.
  - Concurrent sequence allocations produce unique public IDs.
  - Sequence gaps after transaction rollback do not reuse or duplicate IDs.

## Phase 8: Documentation and CI Verification

### IMP-025: Document runtime configuration

- **Priority:** P1
- **Dependencies:** IMP-009, IMP-015, IMP-017
- **Description:** Document environment variables, database settings, HTTPS/proxy settings, idempotency durations, and migration operations.
- **Expected files/packages:** `docs/` operational documentation, configuration property templates
- **Acceptance criteria:**
  - No production credential is stored in source.
  - Default retry and retention values are documented.
  - Local, test, and production profile behavior is clear.
  - Hikari pool limits, connection timeout, and validation settings are documented.
  - Database statement and transaction timeouts are explicitly configured.
  - The application uses an injected UTC clock for expiry calculations.
  - PostgreSQL transaction behavior is verified under READ COMMITTED isolation.

**Human approval:** Required for production environment names and secret-management mechanism.

### IMP-026: Add CI verification pipeline

- **Priority:** P1
- **Dependencies:** IMP-021, IMP-022, IMP-023, IMP-024
- **Description:** Configure CI to build with Java 25, run unit and PostgreSQL integration tests, validate migrations, and package the application.
- **Expected files/packages:** `.github/workflows`, Maven wrapper, test configuration
- **Acceptance criteria:**
  - CI uses JDK 25 and Maven wrapper.
  - Unit and PostgreSQL integration tests run successfully.
  - Migration validation runs before packaging.

**Human approval:** Required for CI code ownership, CI environment/secrets, release access, deployment gates, and approver roles.

### IMP-027: Final requirements traceability review

- **Priority:** P1
- **Dependencies:** IMP-020 through IMP-026
- **Description:** Trace each approved requirement and acceptance criterion to implementation tests and operational configuration.
- **Expected files/packages:** `docs/requirements.md`, `docs/architecture.md`, `docs/design-review.md`, test reports
- **Acceptance criteria:**
  - Every P0 requirement has implementation and test evidence.
  - No approved behavior is intentionally omitted.
  - Remaining unresolved items are explicitly approved exceptions.

**Human approval:** Required for final scope and acceptance sign-off.
