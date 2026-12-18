# Helpdesk Service MVP User Stories

## Employee

### US-EMP-01: Create a support ticket

**As an** Employee, **I want** to create a support ticket with a unique idempotency key, **so that** I can submit a help request and receive an authoritative ticket reference.

- Given I am authenticated with `ROLE_EMPLOYEE`, when I send `POST /api/v1/tickets` with valid fields and a valid `Idempotency-Key` UUID, then exactly one ticket is created for my authenticated employee identity and the response is `201 Created`.
- The response includes the ticket response fields, an initial status of `OPEN`, and `Location: /api/v1/tickets/{ticketId}`.
- If the same employee reuses the key with the same normalized payload before `expiresAt`, then the original ticket is returned with `200 OK`, the original Location header, and no duplicate ticket.
- Missing or invalid authentication returns `401`, and invalid input or key data returns `400`.

### US-EMP-02: Retrieve my own ticket

**As an** Employee, **I want** to retrieve a ticket I own, **so that** I can view its current response details.

- Given I am authenticated with `ROLE_EMPLOYEE`, when I send `GET /api/v1/tickets/{ticketId}` for my own existing ticket, then `200 OK` is returned with the ticket response.
- A malformed public ticket ID returns `400`.
- A valid-format ticket ID that does not exist, or belongs to another employee, returns `404`.
- Retrieval does not change `updatedAt`.

## Support Engineer

### US-SE-01: Create a support ticket

**As a** Support Engineer, **I want** to create a support ticket, **so that** I can submit a support request under my own authenticated identity.

- Given I am authenticated with `ROLE_SUPPORT_ENGINEER`, when I send `POST /api/v1/tickets` with valid fields and a valid `Idempotency-Key` UUID, then the ticket is created for my authenticated support engineer identity and `201 Created` is returned.
- The response includes `OPEN` status and `Location: /api/v1/tickets/{ticketId}`.
- The same idempotency replay, conflict, validation, and authentication rules apply as for employee creation.

### US-SE-02: Retrieve tickets across employees

**As a** Support Engineer, **I want** to retrieve tickets regardless of the employee requester, **so that** I can access tickets within my support role.

- Given I am authenticated with `ROLE_SUPPORT_ENGINEER`, when I send `GET /api/v1/tickets/{ticketId}` for an existing ticket, then `200 OK` is returned.
- A malformed public ticket ID returns `400`.
- A valid-format ticket ID that does not exist or is inaccessible returns `404`.
- Retrieval does not change `updatedAt`.

## System and Security

### US-SYS-01: Authenticate and enforce approved roles

**As the** System, **I want** to authenticate users and enforce role-based access, **so that** only approved principals can use ticket APIs.

- Missing or invalid database-backed HTTP Basic credentials return `401 Unauthorized`.
- Authenticated roles other than `ROLE_EMPLOYEE` or `ROLE_SUPPORT_ENGINEER` return `403 Forbidden`.
- Plain HTTP requests to authenticated API endpoints return `426 Upgrade Required` before authentication processing.
- Plain HTTP requests containing credentials are not redirected.
- All authenticated API communication is HTTPS-only.
- Passwords are stored and verified using BCrypt.

### US-SYS-02: Derive ticket ownership from the authenticated principal

**As the** System, **I want** to derive requester ownership from the authenticated principal, **so that** clients cannot set or spoof the requester.

- `POST /api/v1/tickets` associates the new ticket and idempotency record with the authenticated employee or support engineer.
- The requester is not accepted as an unrestricted client payload field.
- Employee retrieval uses the authenticated employee identity for ownership checks.
- An employee attempting to access another employee's ticket receives `404`, not `403`.
- Support engineers may retrieve tickets across employees.

### US-SYS-03: Enforce idempotency replay and expiry

**As the** System, **I want** to enforce idempotent ticket creation, **so that** an authorized retry returns the original ticket without duplication.

- `POST /api/v1/tickets` requires a valid UUID `Idempotency-Key`.
- Missing, blank, or malformed keys return `400 Bad Request` and do not create a ticket.
- Idempotency keys are globally unique across employees.
- A key associates the successful creation with the original employee and normalized payload.
- The retry window is 24 hours by default and starts at successful ticket creation.
- `expiresAt` is `createdAt + 24 hours`; current time strictly before `expiresAt` is replayable.
- At exactly `expiresAt` or later, reuse returns `409 Conflict` and no new ticket is created.
- A valid matching replay returns `200 OK`, the original ticket, and the original `Location` header.
- Concurrent identical submissions create exactly one ticket; a losing concurrent transaction returns `200` with the original ticket and Location header.
- Ticket and idempotency persistence is atomic: both commit or both roll back.

### US-SYS-04: Detect idempotency conflicts

**As the** System, **I want** to reject incompatible key reuse, **so that** key replay cannot disclose or alter an unrelated ticket.

- Reuse of an existing key by a different employee returns `409 Conflict` without original ticket disclosure.
- Reuse of an existing key with a changed normalized payload returns `409 Conflict`.
- Concurrent reuse with a different payload or employee returns `409 Conflict`.
- Reuse after expiry returns `409 Conflict` and creates no new ticket.
- Database uniqueness conflicts for an existing key are resolved as idempotency outcomes, not internal duplicate-ticket errors.

### US-SYS-05: Retain expired idempotency metadata

**As the** System, **I want** to retain expired-key metadata separately from the retry window, **so that** expired keys remain distinguishable until cleanup.

- Expired-key metadata has a default retention period of 30 days after `expiresAt`.
- Cleanup may delete a record only when metadata_retain_until has been reached or passed.
- After the configured metadata-retention period expires and the record is purged, the key may be accepted as new.
- Cleanup is bounded, transactional, and does not alter tickets.

### US-SYS-06: Generate annual public ticket IDs

**As the** System, **I want** to generate immutable annual public ticket IDs, **so that** tickets have a unique, sequential external reference.

- Successful creation generates `HD-YYYY-NNNNNN`, using the UTC ticket creation year and a six-digit sequence number.
- Numbering resets annually and is global across employees and departments.
- PostgreSQL sequences provide atomic allocation; application counters or in-memory numbering are not used.
- The public ID is protected by a unique database constraint and is separate from the internal database key.
- Concurrent requests receive unique IDs; sequence gaps after transaction rollback are acceptable and sequence numbers are not reused.
- A malformed public ID matching no approved format returns `400`; a valid-format nonexistent ID returns `404`.

### US-SYS-07: Validate and normalize request data

**As the** System, **I want** to validate and normalize ticket input consistently, **so that** accepted data is deterministic and invalid data is rejected safely.

- `subject` and `description` are required, trimmed at both ends, and must not be null, empty, or whitespace-only.
- Subject and description preserve internal spaces and description line breaks after trimming.
- Subject must contain no more than 100 characters after trimming; description must contain no more than 2000.
- `category` is mandatory and accepts only `HARDWARE`, `SOFTWARE`, `NETWORK`, `ACCESS_MANAGEMENT`, `EMAIL_COLLABORATION`, or `OTHER`, case-insensitively.
- `priority` is mandatory and accepts only `LOW`, `MEDIUM`, `HIGH`, or `CRITICAL`, case-insensitively.
- Category and priority are normalized to uppercase and no default is assigned.
- Unsupported categories/priorities, unsupported JSON fields, malformed JSON, and missing fields return `400` with applicable field errors.
- Multiple invalid fields are reported together where validation applies.
- Creation always persists and returns status `OPEN`.
- Payload hashing uses fixed-order, UTF-8 length-prefixed serialization of normalized subject, description, category, and priority with SHA-256.

### US-SYS-08: Return standardized HTTP errors

**As the** System, **I want** to return one standardized error shape, **so that** API consumers receive consistent and safe failure responses.

- Error responses contain `timestamp`, `status`, `error`, `message`, `path`, and `fieldErrors`.
- `400` is used for invalid fields, malformed or unknown JSON, and invalid idempotency keys.
- `401` is used for missing or invalid authentication.
- `403` is used for an authenticated principal lacking an approved role.
- `404` is used for missing or inaccessible tickets.
- `409` is used for idempotency ownership, payload, or expiry conflicts.
- `426` is used for plain HTTP API requests.
- `500` is used for unexpected server failures.
- `503` is used for temporary database or service failures.
- Responses do not expose stack traces, SQL details, or internal exception text.
