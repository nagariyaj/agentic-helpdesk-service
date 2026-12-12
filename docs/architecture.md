# Agentic IT Helpdesk - Technical Architecture

## 1. Purpose and Source of Truth

This document describes the target technical architecture for KAN-5, "Employee should be able to create an IT support ticket," in linked Epic KAN-4.

The source of truth is `docs/requirements.md`. This architecture does not introduce unapproved behavior. It identifies implementation details that remain unresolved in the requirements.

## 2. Architecture Goals

- Secure ticket creation and retrieval through Spring Boot.
- Enforce ownership and role-based authorization at API and service layers.
- Persist tickets and idempotency metadata atomically in PostgreSQL.
- Generate globally unique public ticket IDs with annual PostgreSQL sequences.
- Prevent duplicate concurrent submissions.
- Produce consistent, safe API errors.
- Keep the MVP extensible for JWT/OAuth2 and future ticket-management workflows.

## 3. High-Level Architecture

```text
HTTPS client
    |
    v
Spring Security HTTP Basic Filter Chain
    |
    v
Servlet / REST API Controller
    |
    v
Request Validation and Normalization
    |
    v
Application / Ticket Service
    |
    +--> Authorization and Ownership Policy
    +--> Idempotency Service
    +--> Public Ticket-ID Generator
    |
    v
JPA Repositories
    |
    v
PostgreSQL
```

### 3.1 Component Responsibilities

| Component | Responsibility |
|---|---|
| Security filter chain | HTTPS enforcement, Basic Authentication, authentication principal, role loading |
| REST controller | HTTP mapping, headers, status codes, Location header, response DTO creation |
| Validation components | JSON shape, field constraints, enum parsing, UUID parsing, public ticket-ID format |
| Ticket application service | Normalization, authorization, idempotency orchestration, transaction boundary |
| Idempotency component | Canonical payload hashing, global key lookup, expiry, conflict detection |
| Ticket-ID component | Year-specific sequence lookup, public ticket-ID formatting |
| Authorization policy | Employee ownership and support-engineer cross-ticket access |
| JPA repositories | Transactional persistence and constrained database access |
| Global exception handler | Standardized JSON error responses and safe status mapping |
| PostgreSQL | Ticket data, employees/roles, idempotency records, sequences, uniqueness constraints |

## 4. Layered Package Structure

```text
com.agentic.helpdesk
├── HelpdeskServiceApplication.java
├── config
│   ├── SecurityConfig.java
│   ├── WebConfig.java
│   └── IdempotencyProperties.java
├── security
│   ├── HelpdeskUserDetailsService.java
│   └── TicketAccessPolicy.java
├── api
│   ├── TicketController.java
│   ├── dto
│   │   ├── CreateTicketRequest.java
│   │   ├── TicketResponse.java
│   │   └── ErrorResponse.java
│   └── exception
│       └── GlobalExceptionHandler.java
├── ticket
│   ├── TicketService.java
│   ├── TicketIdGenerator.java
│   ├── TicketCategory.java
│   ├── TicketPriority.java
│   ├── TicketStatus.java
│   └── TicketMapper.java
├── idempotency
│   ├── IdempotencyService.java
│   ├── IdempotencyPayloadHash.java
│   └── IdempotencyState.java
├── domain
│   ├── Ticket.java
│   ├── IdempotencyRecord.java
│   ├── Employee.java
│   ├── Role.java
│   └── EmployeeRole.java
└── repository
    ├── TicketRepository.java
    ├── IdempotencyRecordRepository.java
    ├── EmployeeRepository.java
    └── RoleRepository.java
```

The package names are a recommendation for implementation; no source files are created by this architecture document.

### 4.1 Layer Rules

- Controllers do not access repositories or execute transactions.
- Services coordinate normalization, authorization, idempotency, and persistence.
- Repositories contain persistence operations only.
- Domain entities contain persistence identity and lifecycle data, not HTTP concerns.
- DTOs remain separate from JPA entities.
- Authorization is checked by both a security configuration and a service-level ticket access policy.
- Configuration is externalized through Spring `@ConfigurationProperties`.

## 5. PostgreSQL Data Model

### 5.1 Employee

Purpose:

- Represent database-backed authentication and ticket ownership.
- Store a BCrypt password hash.
- Associate controlled roles.

Proposed fields:

| Field | Type | Rule |
|---|---|---|
| `id` | internal UUID or bigint | Internal primary key; never exposed |
| `username` | varchar | Unique and used for HTTP Basic username |
| `public_id` | varchar | Stable public requester identifier; unique and never uses an internal ID |
| `password_hash` | varchar | BCrypt hash only |
| `enabled` | boolean | Controls account status |
| `created_at` | timestamptz | UTC backend timestamp |

Database constraints:

- Unique constraint on `username`.
- Unique constraint on `public_id`.
- Non-empty checks for `username`, `password_hash`, and `public_id`.
- `password_hash` contains a BCrypt value only.

The requirements leave the exact employee schema unresolved. This proposal assumes one employee record per authenticated account.

### 5.2 Role

Purpose:

- Represent controlled Spring Security authorities.

Proposed fields:

| Field | Type | Rule |
|---|---|---|
| `id` | internal UUID or bigint | Internal primary key |
| `name` | varchar | Unique value, including `ROLE_EMPLOYEE` or `ROLE_SUPPORT_ENGINEER` |

Database constraints:

- Unique constraint on `name`.
- Check that role names use the Spring Security `ROLE_` convention.

Employee and role have a many-to-many relationship through `employee_role`.

The `employee_role` join table must use:

- Composite primary key on `(employee_id, role_id)`.
- Foreign key `employee_id` referencing `employee.id`.
- Foreign key `role_id` referencing `role.id`.
- No duplicate employee-role pair; the composite primary key is the uniqueness constraint.

### 5.3 Ticket

Purpose:

- Store the ticket resource and immutable public identifier.

Proposed fields:

| Field | Type | Rule |
|---|---|---|
| `id` | bigint | Internal primary key |
| `ticket_id` | varchar | Public ID; unique, immutable |
| `requester_id` | bigint/UUID | Foreign key to Employee |
| `subject` | varchar(100) | Trimmed and validated |
| `description` | varchar(2000) | Trimmed and validated |
| `category` | varchar | Enum stored as a string |
| `priority` | varchar | Enum stored as a string |
| `status` | varchar | Enum stored as a string; initial `OPEN` |
| `created_at` | timestamptz | Backend-generated UTC instant |
| `updated_at` | timestamptz | Equal to `created_at` initially |

Database constraints:

- `subject IS NOT NULL`, length between 1 and 100 after stored normalization.
- `description IS NOT NULL`, length between 1 and 2000 after stored normalization.
- `category IN ('HARDWARE', 'SOFTWARE', 'NETWORK', 'ACCESS_MANAGEMENT', 'EMAIL_COLLABORATION', 'OTHER')`.
- `priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')`.
- `status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')` or another migration-owned enum list.
- `ticket_id ~ '^HD-[0-9]{4}-[0-9]{6}$'`.
- `requester_id IS NOT NULL`.
- `updated_at >= created_at`.
- Unique constraint on `(id, requester_id)` to support the idempotency composite foreign key.

Indexes:

- Unique index on `ticket_id`.
- Index on `(requester_id, created_at)`.

Relationships:

- `Ticket.requester` is many-to-one with `Employee`.
- The employee is immutable once assigned.
- `Ticket.id` is never returned.
- `ticket_id` is the public resource identifier.

JPA enum mapping uses `EnumType.STRING`.

### 5.4 IdempotencyRecord

Purpose:

- Globally reserve and resolve an `Idempotency-Key`.
- Preserve enough information to distinguish valid retries, conflicts, and expired keys.

Proposed fields:

| Field | Type | Rule |
|---|---|---|
| `idempotency_key` | UUID | Primary key or unique key |
| `employee_id` | bigint/UUID | Owner of the key |
| `payload_hash` | char(64) | SHA-256 hexadecimal payload hash |
| `ticket_id` | bigint/UUID | Foreign key to Ticket |
| `created_at` | timestamptz | Ticket creation timestamp |
| `expires_at` | timestamptz | `created_at + configured retry window` |
| `metadata_retain_until` | timestamptz | `expires_at + configured metadata retention` |
| `retry_window_seconds` | bigint | Effective retry window persisted for this record |
| `metadata_retention_seconds` | bigint | Effective metadata retention persisted for this record |

Constraints:

- `idempotency_key` is the primary key or has a unique constraint.
- `employee_id` is a non-null foreign key.
- `ticket_id` is a non-null, unique foreign key to `Ticket.id`.
- `employee_id` and `ticket_id` must identify the same employee as `ticket.requester_id`.
- Define a composite foreign key from `(ticket_id, employee_id)` to a uniqueness-protected `(ticket.id, ticket.requester_id)` key.
- Do not implement this invariant with a trigger; application writes and the composite foreign key must enforce it.
- `payload_hash` is exactly 64 lowercase hexadecimal characters.
- `expires_at = created_at + retry_window_seconds` is enforced or established transactionally.
- `metadata_retain_until = expires_at + metadata_retention_seconds` is established transactionally.
- `metadata_retain_until >= expires_at`.

Relationships:

- One idempotency record belongs to one employee.
- One idempotency record refers to one ticket.
- The ticket and idempotency record must be inserted in the same transaction.

Indexes:

- Primary/unique constraint on `idempotency_key`.
- Index on `metadata_retain_until` for scheduled cleanup.
- Unique index on `ticket_id`.

Global key uniqueness is mandatory; employee scoping does not create a composite key.

### 5.5 Entity Relationships

```text
Employee 1 ─── * Ticket
Employee * ─── * Role  (through employee_role)
Employee 1 ─── * IdempotencyRecord
Ticket 1 ─── 1 IdempotencyRecord (idempotency.ticket_id is non-null and unique)
```

Foreign keys and unique constraints enforce ownership and uniqueness independently of application validation.

## 6. REST API Flow

### 6.1 Create Ticket Flow

1. Spring Security authenticates the HTTP Basic username.
2. HTTPS enforcement rejects plain HTTP API traffic with `426`.
3. The controller requires `Idempotency-Key`.
4. Request validation deserializes the JSON body.
5. Unknown JSON fields are rejected.
6. Subject and description are trimmed.
7. Category and priority are normalized and mapped to enums.
8. The service validates authorization for employee or support-engineer role.
9. The service computes the canonical payload SHA-256 hash.
10. The service starts one database transaction.
11. The service inserts or resolves the idempotency record.
12. The service generates or resolves the public ticket ID.
13. The service inserts the ticket and idempotency record atomically.
14. On success, the controller returns `201`, the same ticket response DTO, and a relative Location header.

For an existing idempotent record:

1. Compare employee ownership.
2. If ownership differs, return `409`.
3. Compare payload hashes.
4. If hashes differ, return `409`.
5. If current time is at or after `expiresAt`, return `409`.
6. Before `expiresAt`, resolve and return the original ticket with `200`.

The 200 retry must not update `updatedAt` or create a second ticket.
Every successful idempotent retry, including retries resolved by a concurrent losing transaction, must include `Location: /api/v1/tickets/{ticketId}` for the original ticket.

### 6.2 Retrieve Ticket Flow

1. Spring Security authenticates the principal.
2. Validate the public ticket ID format.
3. Malformed IDs return `400`.
4. Valid-format IDs are queried by public ID.
5. Missing IDs return `404`.
6. Employees use ticket ownership to determine access.
7. Support engineers may retrieve across employees.
8. Inaccessible or nonexistent tickets return `404`.
9. A successful response returns `200` with the ticket response DTO.

The retrieval endpoint does not update `updatedAt`.

### 6.3 Create Request DTO

```json
{
  "subject": "Laptop cannot connect to Wi-Fi",
  "description": "My laptop cannot connect to the office wireless network since this morning.",
  "category": "NETWORK",
  "priority": "HIGH"
}
```

The request DTO excludes `employeeId`, `status`, timestamps, public ticket ID, and internal database ID.

### 6.4 Response DTO

```json
{
  "ticketId": "HD-2026-000001",
  "subject": "Laptop cannot connect to Wi-Fi",
  "description": "My laptop cannot connect to the office wireless network since this morning.",
  "category": "NETWORK",
  "priority": "HIGH",
  "status": "OPEN",
  "createdAt": "2026-12-13T10:30:00Z",
  "updatedAt": "2026-12-13T10:30:00Z",
  "requesterId": "employee-123"
}
```

`requesterId` is the stable public `Employee.public_id`, never `Employee.id`. Its exact format is an implementation convention but must be unique, immutable, and suitable for API use.

## 7. Authentication and Authorization

### 7.1 Authentication

- Use Spring Security HTTP Basic Authentication for the MVP.
- Load the employee and authorities from PostgreSQL.
- Store passwords with BCrypt.
- Use `SecurityContext` as the source of the authenticated employee.
- Do not accept employee identity from request body or query parameters.
- Keep the authentication architecture isolated so JWT/OAuth2 can replace Basic without changing ticket services.

### 7.2 Roles

| Role | Creation | Retrieval |
|---|---|---|
| `ROLE_EMPLOYEE` | Allowed | Own tickets only |
| `ROLE_SUPPORT_ENGINEER` | Allowed | All tickets |

Role names use Spring Security's `ROLE_` convention.

### 7.3 Authorization Enforcement

API layer:

- Endpoint access requires authentication.
- Creation permits both required roles.
- Retrieval may use general authenticated access because ownership is ticket-specific.

Service layer:

- Creation requires the employee or support-engineer role.
- Retrieval compares the ticket requester with the authenticated employee.
- Support engineers bypass the employee-only ownership check.
- `403` is used only for insufficient role; cross-employee employee access is hidden as `404`.

## 8. Idempotency Architecture

### 8.1 Canonical Payload Serialization

Normalize fields first:

- Trim subject and description.
- Normalize category and priority to uppercase.

Serialize in this fixed order:

1. subject
2. description
3. category
4. priority

For each value:

```text
UTF-8 byte length in decimal ASCII + ":" + UTF-8 bytes
```

Concatenate the four length-prefixed values with no field names or extra delimiters. Encode using UTF-8 and hash with SHA-256. Store only the 64-character hexadecimal digest.

This prevents delimiter collisions and makes Unicode hashing dependent on byte length rather than Java character count.

Canonicalization examples:

For ASCII fields:

```text
subject=WiFi
description=No network
category=NETWORK
priority=HIGH
```

The canonical byte sequence is:

```text
4:WiFi10:No network7:NETWORK4:HIGH
```

For Unicode values:

```text
subject=Café
description=Réseau indisponible
category=NETWORK
priority=HIGH
```

The UTF-8 byte lengths are calculated before concatenation. `Café` is 5 UTF-8 bytes and `Réseau indisponible` is 20 UTF-8 bytes because the é character occupies two bytes. The canonical sequence begins:

```text
5:Café20:Réseau indisponible7:NETWORK4:HIGH
```

The ASCII canonical value has SHA-256:

```text
f2feb160cc3514ef9a359176b1f1f066e0593f3e4f9bd33cd47e49b165f9d986
```

The Unicode canonical value has SHA-256:

```text
04d54c3d09354cf9ce42636b2c251c7917d1e764ded3396f77beb58b747a5013
```

These digests must be asserted in unit tests. Hashing occurs only after `subject` and `description` trimming and category/priority uppercase normalization.

### 8.2 Key Lifecycle

The retry window and metadata retention are separate:

- `expiresAt = createdAt + helpdesk.idempotency.retry-window`
- Default retry window: 24 hours.
- Default metadata retention: 30 days after `expiresAt`.
- A key is valid strictly before `expiresAt`.
- At exactly `expiresAt`, it is expired.
- Expired metadata remains until `metadata_retain_until`.
- After metadata retention expires and cleanup removes the record, the key may be accepted as new.
- Persist effective retry-window and metadata-retention durations on each idempotency record.
- `createdAt`, `expiresAt`, and `metadataRetainUntil` are UTC `timestamptz` values.
- Use PostgreSQL `TIMESTAMPTZ` and one UTC clock source across application nodes.
- Persist `createdAt`, `expiresAt`, and `metadataRetainUntil` in the ticket creation transaction.
- Cleanup runs on a schedule and deletes only records where `metadata_retain_until <= current_transaction_timestamp()`.
- Cleanup must never delete a record before `metadata_retain_until`; it must also preserve every record until at least `expiresAt`.

The exact property names and cleanup scheduling remain implementation decisions, but no implementation may alter the default behavior.

### 8.3 Scheduled Metadata Cleanup

- A scheduled application job queries only `IdempotencyRecord` rows whose `metadata_retain_until <= now()`.
- Each deletion is a short, transactionally isolated operation or bounded batch.
- No cleanup query may delete a row based only on `expiresAt`; `metadata_retain_until` is authoritative.
- The default is 30 days after `expiresAt`, while the effective retained timestamp is stored with the record.
- Purged records are absent from the database and may then be accepted as new keys.
- Cleanup history is not part of ticket or idempotency API responses.

### 8.4 Concurrent Transaction Strategy

The recommended transaction flow is:

1. The winner or first request starts one short write transaction.
2. It allocates the annual public ticket ID and inserts the ticket.
3. It inserts the idempotency record with the globally unique key and a non-null unique reference to that ticket.
4. If both inserts succeed, the ticket and idempotency record commit atomically.
5. If the idempotency unique constraint rejects the key, PostgreSQL aborts the losing transaction.
6. The losing transaction rolls back automatically, including the ticket insert and any transaction-local work.
7. The loser starts a separate read transaction and resolves the committed idempotency record and referenced ticket.
8. It verifies employee ownership and the normalized payload hash.
9. Matching employee and payload before `expiresAt` return `200` with the existing ticket.
   The response includes the original ticket's relative Location header.
10. A different employee or payload returns `409`.
11. An expired key returns `409`.
12. The loser performs no ticket insert or public-ID allocation after the uniqueness conflict.

The database unique constraint on `idempotency_key` is the concurrency authority. A service pre-check may improve the fast path but is not authoritative. A bounded, transaction-safe read retry may be used if the winner's commit is not yet visible, but it must stop after a small configured retry count and must never create a second ticket.

### 8.5 Failure Semantics

- Ticket and idempotency insertion failure roll back both.
- Sequence allocation is not rolled back, so sequence gaps are acceptable.
- Idempotency uniqueness conflict does not become `500`.
- A known owner/payload conflict becomes `409`.
- Database outages become `503`.
- Unexpected failures become `500`.

## 9. Ticket ID Generation

### 9.1 Public Format

```text
HD-YYYY-NNNNNN
```

For a ticket created in 2026:

```text
HD-2026-000001
```

### 9.2 PostgreSQL Sequence Strategy

Use one PostgreSQL sequence per calendar year, for example:

```text
ticket_id_seq_2026
```

The sequence number is:

1. generated atomically with `nextval()`;
2. zero-padded to six digits;
3. combined with the creation year;
4. validated by a unique database constraint.

Sequence allocation is transaction-independent in PostgreSQL. A rollback may leave sequence gaps, but it does not reuse a previously issued public ID. Public ID uniqueness is enforced independently.

### 9.3 Year Initialization

Use Flyway or Liquibase migrations to create sequences for known or current years. Migration-owned sequence names and initial values are source-controlled and deployed before application traffic.

If a future calendar year receives the first ticket without a migration for that year:

- validate the four-digit creation year;
- verify whether the corresponding sequence exists;
- do not execute runtime `CREATE SEQUENCE`, `ALTER SEQUENCE`, or other DDL;
- return a controlled `503 Service Unavailable` while the deployment's migration is pending;
- do not fall back to application counters or reuse sequence values.

Migration precreation is preferred for planned future years. A migration must create the future-year sequence before application deployment serves traffic for that year.

### 9.4 Sequence Overflow

- Configure each annual sequence with `MAXVALUE 999999`.
- Before formatting a public ID, verify the allocated number is between 1 and 999999.
- If the sequence reaches or exceeds the six-digit limit, PostgreSQL must not return a value that creates an invalid public ID.
- The service returns a controlled `503` for temporary numbering capacity failure or `500` if it is a permanent configuration error.
- Do not silently reset or reuse the sequence, reuse prior IDs, or generate a value beyond six digits.

## 10. Validation Strategy

### 10.1 Header Validation

- Validate that `Idempotency-Key` exists and is not blank.
- Parse it as a UUID.
- Store it in normalized UUID form.
- Missing or malformed keys return `400`.

### 10.2 Body Validation

Apply Bean Validation and service normalization:

- subject: not null/blank, 1-100 characters after trimming;
- description: not null/blank, 1-2000 characters after trimming;
- category: required and in enum;
- priority: required and in enum;
- unknown fields: reject;
- malformed JSON: return `400`.

Category and priority are case-insensitive at input and normalized to uppercase.

### 10.3 Public Ticket-ID Validation

- Validate against `^HD-[0-9]{4}-[0-9]{6}$`.
- Invalid format: `400`.
- Valid format not found: `404`.
- Found but inaccessible to an employee: `404`.
- Support engineers may retrieve existing accessible tickets.

## 11. Global Exception Handling

Use a Spring `@RestControllerAdvice`-style global handler that maps domain and framework exceptions to the approved response.

Required response fields:

```json
{
  "timestamp": "2026-12-13T10:30:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Invalid ticket submission",
  "path": "/api/v1/tickets",
  "fieldErrors": [
    {
      "field": "subject",
      "message": "Subject must not be blank"
    }
  ]
}
```

The handler maps:

| Exception/category | HTTP status |
|---|---:|
| Missing/invalid fields | 400 |
| Malformed JSON or unknown fields | 400 |
| Missing/invalid authentication | 401 |
| Insufficient role | 403 |
| Missing/inaccessible ticket | 404 |
| Idempotency conflict | 409 |
| Plain HTTP API request | 426 |
| Unexpected server failure | 500 |
| Temporary database/service failure | 503 |

Field validation errors must be collected and returned together. Internal exception text and stack traces must not be returned.
Spring Security `AuthenticationEntryPoint`, `AccessDeniedHandler`, and the plain-HTTP protocol filter use this same response shape rather than framework-specific HTML or text responses.

## 12. Security Architecture

### 12.1 HTTPS

- All authenticated API communication must use HTTPS.
- Plain HTTP API requests are rejected with `426 Upgrade Required`.
- Do not redirect requests that contain HTTP Basic credentials.
- TLS termination may occur at the reverse proxy or application listener.
- A reverse proxy is trusted only for explicitly configured proxy networks.
- Configure `Forwarded` or `X-Forwarded-Proto` handling narrowly so `X-Forwarded-Proto=https` is accepted only from the trusted proxy.
- Trust forwarded protocol headers only from an explicit allowlist of proxy networks or addresses.
- Reject or ignore conflicting forwarded protocol headers, including conflicting schemes in separate forwarded headers.
- Reject untrusted requests that present forwarded HTTPS headers instead of forwarding their plain/HTTPS status as trusted.
- The application must reject plain HTTP before the Spring Security Basic Authentication filter authenticates credentials.
- If TLS terminates upstream, the application must confirm the forwarded HTTPS decision and must not bypass it for authenticated endpoints.

### 12.2 Basic Authentication

- BCrypt is used for password storage.
- Authentication credentials are verified against PostgreSQL.
- Authentication failures return `401`.
- Role checks return `403` where role is insufficient.
- Cross-employee employee access is hidden as `404` to avoid disclosure.

Define custom Spring Security components using the same standardized JSON `ErrorResponse` structure:

- `AuthenticationEntryPoint` for missing or invalid Basic Authentication; write `401` with `timestamp`, `status`, `error`, `message`, `path`, and `fieldErrors`.
- `AccessDeniedHandler` for authenticated users without the required role; write `403` using the same envelope without revealing inaccessible resources.
- An HTTP protocol filter before authentication writes `426` using the same envelope for plain HTTP API requests.
- No Spring Security failure response may bypass the standardized JSON response or expose authentication internals.

### 12.3 Secrets and Configuration

Use environment variables or externalized Spring configuration for:

- PostgreSQL URL and credentials;
- HTTPS deployment settings;
- idempotency retry window;
- expired-key metadata retention;
- account and role provisioning inputs;
- future JWT/OAuth2 settings.

Do not commit production credentials or password values. Use separate local, test, and production profiles.

### 12.4 Additional Security Controls

- Reject unknown JSON fields.
- Never expose internal database IDs in API responses.
- Never include stack traces in API errors.
- Hide inaccessible existing tickets as `404`.
- Apply authorization in service and API layers.
- Rate limiting is not currently approved but may be added later.

## 13. Configuration

Recommended Spring Boot properties:

```properties
helpdesk.idempotency.retry-window=24h
helpdesk.idempotency.expired-key-metadata-retention=30d
spring.datasource.url=jdbc:postgresql://localhost:5432/helpdesk_db
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.show-sql=false
spring.jpa.properties.hibernate.format_sql=true
server.port=8443
```

The exact property binding names and duration syntax require implementation convention. The listed names align with the requirements:

- `helpdesk.idempotency.retry-window`
- `helpdesk.idempotency.expired-key-metadata-retention`

Configuration changes must not rewrite historical idempotency records. At successful creation, convert each effective duration to persisted seconds and persist `expiresAt` and `metadata_retain_until` together with the key.

Recommended environment separation:

- `application-local.properties`
- `application-test.properties`
- `application-prod.properties`

Production `ddl-auto` must not remain `update`; schema migration should be externally controlled.

## 14. Transaction Boundaries

- A create-ticket operation executes in one transaction.
- Ticket and idempotency record are committed together.
- A rollback removes both records.
- Sequence allocation may leave gaps and is not rolled back.
- Idempotency lookup and uniqueness handling remain in the transaction or a transaction-safe retry boundary.
- Ticket retrieval is read-only and does not require a write transaction.

JPA-level transaction management is suitable for the MVP. PostgreSQL constraints provide a final uniqueness guard.

### 14.1 Database and Transaction Scalability

- Use HikariCP with deployment-sized minimum/maximum pool settings; defaults must not be assumed in production.
- Keep create-ticket transactions short: normalize before opening the transaction, perform only allocation and two-row persistence in it, then commit.
- Use PostgreSQL READ COMMITTED isolation for create and retry operations; do not require Serializable isolation for the MVP.
- Configure database statement and transaction timeouts appropriate to the deployment.
- Configure Hikari connection timeout and validation without creating unbounded request blocking.
- Do not hold database transactions open while formatting external responses or waiting for external systems.
- Loser resolution uses a separate short read transaction and a bounded lookup retry.

## 15. Testing Strategy

### 15.1 Unit Tests

- Field normalization and validation.
- Case-insensitive enum conversion.
- Canonical payload serialization and SHA-256 length-prefix behavior.
- Idempotency expiry boundary.
- Public ticket-ID format validation.
- Authorization policy behavior.
- BCrypt password verification integration.

### 15.2 Service Tests

- Employee ticket creation.
- Support-engineer ticket creation.
- Same-key matching-payload retry.
- Different employee key reuse.
- Different payload key reuse.
- Expired key.
- Concurrent matching submissions.
- Concurrent conflicting submissions.
- Transaction rollback.
- Sequence allocation behavior.

### 15.3 Controller Tests

- `201`, `200`, `400`, `401`, `403`, `404`, `409`, `426`, `500`, and `503` responses.
- Location header.
- Standardized error JSON.
- Unknown JSON fields.
- Missing/malformed idempotency key.
- Public ID validation.

MockMvc or Spring Boot WebMVC test support may be used for HTTP behavior.

### 15.4 Repository and PostgreSQL Tests

- Unique ticket ID constraint.
- Global idempotency key uniqueness.
- Employee ownership relationship.
- Ticket/idempotency atomicity.
- Concurrent insert behavior.
- Sequence behavior and gap semantics.
- Flyway or Liquibase migration startup and rollback/validation behavior.
- CHECK constraints and unique usernames/public IDs.
- Cleanup behavior based on `metadata_retain_until`.

Use PostgreSQL Testcontainers for integration tests. The test profile must start a disposable PostgreSQL instance matching supported PostgreSQL behavior for constraints, sequences, transactions, cleanup, and concurrent inserts. Testcontainers is preferred over an embedded or mocked database for these persistence guarantees.

### 15.5 Security Tests

- Unauthenticated create/retrieve requests.
- Employee can retrieve own ticket.
- Employee cannot retrieve another employee's ticket.
- Support engineer can retrieve across employees.
- Role loading and password authentication.
- Plain HTTP behavior and `426`.

### 15.6 Test Scope

The existing `@SpringBootTest` context-load test is a smoke test only. The implementation should preserve it and add targeted unit, service, repository, controller, security, and concurrency tests.

## 16. Technical Risks

| Risk | Impact | Mitigation |
|---|---|---|
| Basic Authentication credentials exposed over HTTP | Critical credential and ticket data disclosure | HTTPS-only enforcement and `426` for plain HTTP |
| Idempotency uniqueness race | Duplicate ticket creation or incorrect conflict | Database unique constraint and atomic transaction |
| Losing transaction cannot resolve winner | Incorrect `500` or duplicate | Transaction-safe record lookup and bounded recovery |
| Sequence missing for a future year | Ticket creation temporarily unavailable | Predeploy a migration-owned annual sequence; do not execute runtime DDL |
| Hash canonicalization mismatch | Same payload may appear conflicting | Fixed length-prefixed UTF-8 serialization and tests |
| Expiry boundary clock mismatch | Wrong `200`/`409` behavior | Store UTC instants and use backend clock consistently |
| Cleanup before retry expiry | Valid retry becomes `409` or new | Separate cleanup settings and cleanup guards |
| Metadata purge too aggressive | Expired key loses conflict history | Default 30-day metadata retention after expiry |
| Employee disclosure | Cross-employee ticket existence revealed | `404` for inaccessible existing tickets |
| `ddl-auto=update` in production | Unexpected schema drift | Use migration tooling and `ddl-auto=validate` |

## 17. Important Design Choices

1. JPA is used for domain and relational persistence, while PostgreSQL sequences remain database-native.
2. Public and internal ticket identifiers are separate.
3. The idempotency record is a first-class database entity.
4. Global idempotency uniqueness is enforced with a primary or unique key.
5. Transactional uniqueness is the concurrency authority.
6. HTTP and service authorization are deliberately separate.
7. Cross-employee employee access returns `404` rather than `403`.
8. Plain HTTP does not redirect credential-bearing requests; it returns `426`.
9. Ticket and idempotency persistence share one transaction.
10. Canonical hashing prevents ambiguous payload comparison.
11. Sequence gaps are acceptable; sequence reuse is not.
12. Expiry and metadata retention use separate configurable intervals.

## 18. Future Extensibility

### JWT/OAuth2

Replace HTTP Basic authentication while retaining:

- the employee principal;
- role authorities;
- ticket ownership policy;
- REST contracts.

Do not implement JWT/OAuth2 for KAN-5.

### Ticket Management Workflow

Future stories may add:

- support-engineer assignment;
- status transitions;
- resolution notes;
- list/search APIs;
- reporting.

Ticket status is represented by an extensible enum and retrieval DTO fields remain compatible.

### Attachments

Add a separate attachment entity and object-storage integration. Ticket creation must remain unchanged for MVP.

### Configurable Categories and Priorities

The MVP uses fixed Java enums. A future database-backed configuration entity may replace or supplement enums, but this is outside KAN-5.

### API Evolution

Keep `/api/v1` stable. Introduce `/api/v2` for incompatible changes rather than changing the existing contract.

### Migrations

A Flyway or Liquibase migration module is required before production schema evolution.

- Migrations are the only owner of production schema changes.
- Each migration is reviewed, versioned, and applied once in test and production environments.
- The first migration defines baseline tables, keys, foreign keys, checks, indexes, and known-year sequences.
- Later migrations must preserve public ticket IDs and idempotency records unless a documented migration explicitly changes them.
- Spring `spring.jpa.hibernate.ddl-auto` must be `validate` in test and production.
- Local development may use a migration-backed database only; `create`, `create-drop`, or `update` must not be used.
- Migration startup and schema validation are tested in PostgreSQL Testcontainers.
