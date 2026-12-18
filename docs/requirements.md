# Agentic IT Helpdesk - Ticket Creation Requirements

## 1. Traceability

- **Linked Epic:** KAN-4 - HELP-EPIC-01 - IT Helpdesk Ticket Management
- **User Story:** KAN-5 - Employee should be able to create an IT support ticket
- **Source:** Jira KAN-5, linked Epic KAN-4, approved consolidated requirements, and approved clarifications.

The Epic establishes centralized ticket management, role-based access, assignment and tracking, resolution workflow, and reporting. Assignment, resolution, and reporting are outside KAN-5.

## 2. Scope

### In scope

- Authenticated ticket creation and retrieval.
- Employee ticket ownership and role-based authorization.
- Field validation and normalization.
- Unique public ticket IDs.
- Initial `OPEN` status.
- UTC timestamps.
- Idempotent duplicate-submission prevention.
- Standardized errors.
- Database-backed HTTP Basic Authentication.
- BCrypt passwords.
- PostgreSQL persistence and annual ticket sequences.
- HTTPS-only authenticated API communication.

### Out of scope

- Attachments.
- Ticket editing or reassignment.
- Status transitions and resolution workflow.
- Reporting and monitoring.
- Administrative configuration UI.
- JWT or OAuth2.
- Unauthenticated ticket submission.
- Ticket list endpoint.
- Configurable category or priority lists.

Attachment support is a future enhancement and separate story.

## 3. Actors and Permissions

### ROLE_EMPLOYEE

- May create tickets.
- May retrieve only tickets created by that employee.
- Must not retrieve another employee's ticket.

### ROLE_SUPPORT_ENGINEER

- May create tickets.
- May retrieve tickets across employees.
- Ticket management and resolution workflows remain outside KAN-5.

### Unauthenticated or Invalid User

- Missing or invalid authentication returns HTTP 401.
- Authentication responses must not disclose ticket or system details.

## 4. Authentication and Authorization

- Use Spring Security database-backed HTTP Basic Authentication.
- Require HTTPS for all authenticated API communication using HTTP Basic Authentication.
- Plain HTTP must not transmit credentials or authenticated ticket API requests.
- Plain HTTP API requests must be rejected with HTTP 426 Upgrade Required before authentication processing.
- Do not redirect requests containing HTTP Basic credentials.
- Store users and passwords in PostgreSQL.
- Store passwords using BCrypt.
- Identify the authenticated employee through Spring Security's `SecurityContext`.
- Never accept `employeeId` in the creation request.
- Both creation and retrieval require authentication.
- Architecture must remain extensible for future JWT or OAuth2 integration.
- Creation is permitted to `ROLE_EMPLOYEE` and `ROLE_SUPPORT_ENGINEER`.
- Employees may retrieve only their own tickets.
- Support engineers may retrieve tickets across employees.
- Enforce authorization at API and service layers.
- A nonexistent or inaccessible ticket returns HTTP 404.

## 5. Ticket Data

### 5.1 Request fields

| Field | Required | Rules |
|---|---:|---|
| `subject` | Yes | 1-100 characters after trimming |
| `description` | Yes | 1-2000 characters after trimming |
| `category` | Yes | Predefined, case-insensitive enum |
| `priority` | Yes | Predefined, case-insensitive enum |
| `Idempotency-Key` header | Yes | Valid UUID |

The request accepts only `subject`, `description`, `category`, and `priority`. Unknown JSON fields return HTTP 400.

### 5.2 Response fields

Successful responses contain:

- `ticketId`
- `subject`
- `description`
- `category`
- `priority`
- `status`
- `createdAt`
- `updatedAt`
- `requesterId`

Do not expose internal database IDs, passwords, or sensitive information.

### 5.3 Subject and description

- Remove leading and trailing whitespace before validation and persistence.
- Preserve internal spaces, repeated spaces, and description line breaks.
- Reject `null`, empty, or whitespace-only values.
- Apply lengths after trimming.
- Store and return normalized values.
- Do not alter content beyond trimming leading and trailing whitespace.

### 5.4 Category

Use a Java enum:

- `HARDWARE`
- `SOFTWARE`
- `NETWORK`
- `ACCESS_MANAGEMENT`
- `EMAIL_COLLABORATION`
- `OTHER`

Category is mandatory. Input matching is case-insensitive. Accepted values are normalized and stored/returned in uppercase. Blank or unsupported values return HTTP 400. No default is assigned.

### 5.5 Priority

Use a Java enum:

- `LOW`
- `MEDIUM`
- `HIGH`
- `CRITICAL`

Priority is mandatory. Input matching is case-insensitive. Accepted values are normalized and stored/returned in uppercase. Blank or unsupported values return HTTP 400. No default is assigned.

### 5.6 Status

- Use Java enum `TicketStatus`.
- Initial status is always `OPEN`.
- Store it as a string using `@Enumerated(EnumType.STRING)`.
- Return status as `"OPEN"` in JSON.
- Creation requests cannot set status.
- Future workflow states may include `IN_PROGRESS`, `RESOLVED`, and `CLOSED`.

## 6. Public Ticket ID

Format:

```text
HD-YYYY-NNNNNN
```

- `YYYY` is the ticket creation year.
- `NNNNNN` is a zero-padded sequential number.
- Numbering resets annually and is global across employees and departments.
- Public IDs are immutable.
- The database primary key is separate from the public ID.
- A unique database constraint protects the public ID.
- Malformed public IDs or IDs that do not match `HD-[0-9]{4}-[0-9]{6}` return HTTP 400.
- A public ID with the valid format but no matching ticket returns HTTP 404.
- An existing ticket that is inaccessible to the authenticated employee returns HTTP 404.
- Generate IDs exclusively in the backend using PostgreSQL sequences.
- Maintain a separate sequence for each year.
- Use `nextval()` for atomic allocation.
- Safely initialize or create a year sequence on first use.
- Never use application counters or in-memory numbering.
- Never reuse sequence numbers after transaction rollback.
- Concurrent requests must not generate duplicate IDs.

## 7. Timestamps

- Generate `createdAt` and `updatedAt` on the backend.
- Return UTC ISO-8601 timestamps.
- A newly created ticket has identical `createdAt` and `updatedAt`.
- `updatedAt` changes only after a successful ticket modification.
- Reads and idempotent retries do not change `updatedAt`.

## 8. REST API

API version prefix: `/api/v1`.

### Create ticket

```text
POST /api/v1/tickets
```

```http
Authorization: Basic <credentials>
Idempotency-Key: <valid-UUID>
Content-Type: application/json
```

Request example:

```json
{
  "subject": "Laptop cannot connect to Wi-Fi",
  "description": "My laptop cannot connect to the office wireless network since this morning.",
  "category": "NETWORK",
  "priority": "HIGH"
}
```

Success:

- Status: `201 Created`
- Location: `/api/v1/tickets/HD-2026-000001`

Response example:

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

The Location header points to the public ticket retrieval endpoint.

### Retrieve ticket

```text
GET /api/v1/tickets/{ticketId}
```

Success status: `200 OK`. Its response structure is the same as the creation response.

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

Employees may retrieve only their own tickets. Support engineers may retrieve tickets across employees. A nonexistent or inaccessible ticket returns HTTP 404.

## 9. Idempotency

- `Idempotency-Key` is mandatory for creation.
- Missing or blank values return HTTP 400.
- Values must be valid UUIDs.
- Malformed UUID values return HTTP 400.
- Normalize valid UUID values consistently before lookup.
- Validate the header before idempotency processing or creation.
- Enforce global uniqueness of `Idempotency-Key` across all employees.
- Associate every key with the authenticated employee that originally created the ticket.
- The frontend generates a UUID for each new intentional submission.
- The frontend reuses the key for retries of the same submission.
- The 24-hour retry window starts at the successful ticket creation timestamp.
- Define `expiresAt = createdAt + 24 hours`.
- A key is valid only when the current time is strictly before `expiresAt`; at exactly `expiresAt`, the key is expired.
- The 24-hour retry window is configurable through application properties.
- Preserve separate settings for the retry window and expired-key metadata retention.
- The expired-key metadata retention default is 30 days after `expiresAt` and must be configurable.
- Never purge an idempotency key before its retry window expires.
- Preserve sufficient key, payload hash, employee ownership, creation time, `expiresAt`, and metadata-retention metadata after the 24-hour retry window.
- After the configured metadata retention period expires and the record is purged, that key may be treated as new.
- Reject a reused expired key with HTTP 409 based on preserved metadata; do not purge the key record before the configured metadata retention period.
- Metadata retention must be sufficient to distinguish an expired key from an unknown key and must prevent reuse of an expired key.

### Payload hash

- Trim subject and description before hashing.
- Normalize category and priority to uppercase.
- Canonicalize the four fields in fixed order: subject, description, category, priority.
- For each field, represent the UTF-8 byte length in decimal ASCII followed by a colon and the field bytes.
- Encode the complete canonical value as UTF-8 and generate the SHA-256 hash.
- Do not add delimiters or field names outside the length-prefixed field encoding.
- Length prefixes are measured in UTF-8 bytes, not characters.
- Store the hash with the key and employee ID.
- Never store or compare raw payloads for idempotency validation.
- Matching hashes indicate an idempotent retry.
- Differing hashes indicate a payload conflict.

### Reuse behavior

- Same employee, key, and matching payload: HTTP 200 with the original ticket and Location header.
- Any different employee reusing an existing key: HTTP 409 without original ticket disclosure.
- Same employee with a changed payload: HTTP 409.
- Expired key: HTTP 409 and no new ticket.
- Enforce global key uniqueness and employee ownership at database and service layers.
- A database uniqueness conflict for an existing key must be handled as an idempotency conflict, not an internal duplicate or ticket-creation error.

### Atomic persistence

- Persist the ticket and its idempotency record atomically within a single database transaction.
- A transaction that fails must roll back both the ticket and the idempotency record.
- Never persist a ticket without its idempotency record or persist an idempotency record without its ticket.
- Concurrent submissions with the same key and identical normalized payload must create exactly one ticket.
- The losing concurrent transaction must resolve the existing idempotency record and return the original ticket with HTTP 200.
- Concurrent reuse with a different payload or different employee must return HTTP 409.
- No duplicate ticket may be created by concurrent submissions.

Idempotency-key validation example:

```json
{
  "timestamp": "2026-12-13T10:30:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Invalid or missing Idempotency-Key header",
  "path": "/api/v1/tickets",
  "fieldErrors": [
    {
      "field": "Idempotency-Key",
      "message": "A valid UUID is required"
    }
  ]
}
```

## 10. Standardized Error Response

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

The response includes:

- `timestamp`: UTC ISO-8601 timestamp generated by the backend.
- `status`: HTTP status code.
- `error`: Standard HTTP reason phrase.
- `message`: Safe, meaningful summary.
- `path`: Request path.
- `fieldErrors`: Field name and validation message pairs.

Return all applicable field validation errors together. Non-validation failures may use an empty `fieldErrors` collection.

## 11. HTTP Status Codes

| Code | Behavior |
|---:|---|
| `201 Created` | New ticket successfully created; return ticket and Location header. |
| `200 OK` | Ticket retrieved or valid idempotent retry returned. |
| `400 Bad Request` | Missing/invalid fields, malformed JSON, unknown fields, or invalid idempotency key. |
| `401 Unauthorized` | Authentication missing or invalid. |
| `403 Forbidden` | Authenticated user lacks permission. |
| `404 Not Found` | Ticket does not exist or is inaccessible. |
| `409 Conflict` | Key belongs to another employee, payload differs, or key is expired. |
| `426 Upgrade Required` | Plain HTTP API request received; HTTPS is required and credentials must not be transmitted over plain HTTP. |
| `500 Internal Server Error` | Unexpected server failure. |
| `503 Service Unavailable` | Temporary database or service failure. |

Never expose stack traces, SQL details, implementation exceptions, or sensitive information.

## 12. Edge Cases

- Concurrent submissions must receive unique public IDs.
- Concurrent submissions with the same key and identical payload create exactly one ticket; the loser returns HTTP 200 with the original ticket.
- Concurrent reuse with a changed payload or different employee returns HTTP 409.
- Database uniqueness is the final public-ID guard.
- Valid repeated submissions must not create duplicate tickets.
- Same employee, key, and matching payload return the original ticket.
- Changed payload or another employee using the same key returns HTTP 409.
- Expired keys return HTTP 409 and never create a new ticket.
- A key is valid only when the current time is strictly before `expiresAt`.
- At exactly `expiresAt`, the key is expired and returns HTTP 409.
- Expired-key metadata remains retained for the configured metadata retention period.
- After metadata retention expires and the record is purged, the key may be treated as new.
- Malformed public ticket IDs return HTTP 400.
- Valid-format nonexistent public ticket IDs return HTTP 404.
- Existing public tickets inaccessible to the employee return HTTP 404.
- Ticket and idempotency persistence is atomic.
- Missing or invalid authentication returns HTTP 401.
- An employee accessing another employee's ticket returns HTTP 404.
- Database unavailability returns HTTP 503.
- Unexpected server failures return HTTP 500.
- Whitespace-only subject or description returns HTTP 400.
- Subject over 100 characters after trimming returns HTTP 400.
- Description over 2000 characters after trimming returns HTTP 400.
- Unsupported category or priority returns HTTP 400.
- Mixed-case enum values normalize to uppercase.
- Unknown JSON fields return HTTP 400.
- Malformed JSON returns HTTP 400.
- Multiple invalid fields return all applicable errors together.
- Unicode, line breaks, and repeated internal spaces follow the approved normalization rules.

## 13. Acceptance Criteria

### AC-01: Employee Ticket Creation

- **Given** an authenticated `ROLE_EMPLOYEE`
- **When** valid fields and a valid idempotency key are submitted
- **Then** one ticket is created for the authenticated employee
- **And** HTTP 201 is returned with the response and Location header.

### AC-02: Support Engineer Ticket Creation

- **Given** an authenticated `ROLE_SUPPORT_ENGINEER`
- **When** valid fields and a valid idempotency key are submitted
- **Then** one ticket is created for the authenticated support engineer.

### AC-03: Mandatory and Trimmed Fields

- Missing, `null`, empty, or whitespace-only subject or description returns HTTP 400 with field errors.
- Surrounding whitespace is removed.
- Internal content is preserved.

### AC-04: Length Validation

- Subject over 100 characters after trimming returns HTTP 400.
- Description over 2000 characters after trimming returns HTTP 400.

### AC-05: Category and Priority

- Missing, unsupported, or blank values return HTTP 400.
- Mixed-case accepted values normalize to uppercase.
- No default value is assigned.

### AC-06: Ticket ID and Status

- A successful creation produces a unique `HD-YYYY-NNNNNN` public ID.
- Initial status is `OPEN`.
- The public ID remains unchanged.

### AC-07: Timestamps

- New ticket `createdAt` and `updatedAt` are equal UTC ISO-8601 timestamps.
- Read-only retrieval and idempotent retry do not change `updatedAt`.

### AC-08: Ticket Retrieval

- Employee retrieves their own existing ticket: HTTP 200.
- Employee retrieves another employee's ticket: HTTP 404.
- Support engineer retrieves an existing ticket: HTTP 200.
- Malformed or invalid-format ticket ID: HTTP 400.
- Valid-format nonexistent ticket ID: HTTP 404.
- Existing ticket inaccessible to the employee: HTTP 404.

### AC-09: Valid Idempotent Retry

- Same employee, key, and normalized payload before `expiresAt`: HTTP 200.
- At exactly `expiresAt`, the key is expired and returns HTTP 409.
- The original ticket and Location header are returned.
- No duplicate ticket is created.
- Concurrent identical retries create exactly one ticket, and the losing transaction returns HTTP 200 with the original ticket.

### AC-10: Idempotency Conflicts

- Reuse by a different employee: HTTP 409 without ticket disclosure.
- Reuse by the same employee with changed payload: HTTP 409.
- Reuse after expiry: HTTP 409 and no new ticket.
- A key is unique globally across all employees.
- Concurrent reuse with changed payload or a different employee: HTTP 409.
- After configured metadata retention expires and the record is purged, the key may be accepted as new.

### AC-11: Idempotency-Key Validation

- Missing, blank, or malformed key: HTTP 400 and no ticket created.

### AC-12: Unknown Fields and Malformed JSON

- Unsupported JSON field: HTTP 400 and field identification.
- Malformed JSON: HTTP 400.

### AC-13: Authentication and Authorization

- Missing or invalid authentication: HTTP 401.
- Authenticated role other than `ROLE_EMPLOYEE` or `ROLE_SUPPORT_ENGINEER`: HTTP 403.
- Stored passwords are BCrypt-hashed.
- Authenticated API communication uses HTTPS.
- HTTP Basic credentials are not sent over plain HTTP.
- Plain HTTP API requests are rejected with HTTP 426 and are not redirected when credentials are present.

### AC-14: Failure Handling

- Temporary database/service failure: HTTP 503 with the standardized error response.
- Unexpected server failure: HTTP 500 without internal details.
- Ticket and idempotency record persistence either commits both or rolls back both.

### AC-15: Standardized Errors

- Failures include `timestamp`, `status`, `error`, `message`, `path`, and `fieldErrors`.
- Multiple invalid fields return all applicable field errors together.

## 14. Assumptions

- The application has persistent employee identities and role records.
- Both employee and support engineer roles may create tickets.
- Support engineers may retrieve tickets across employees.
- Basic Authentication credentials are available through the database-backed MVP security implementation.
- The public ticket ID is externally visible; the internal database key is not.
- UTC is the canonical timestamp timezone.

## 15. Constraints

- PostgreSQL stores ticket and idempotency data.
- PostgreSQL sequences generate public ticket numbers.
- Passwords use BCrypt.
- Spring Security provides authentication and authorization.
- Authenticated HTTP Basic communication uses HTTPS.
- Ticket status uses enum-string storage.
- Category and priority use Java enums.
- Idempotency comparison uses a stored SHA-256 payload hash.
- Payload hashes use fixed-order, length-prefixed UTF-8 canonical serialization.
- Idempotency keys are globally unique across employees.
- Ticket and idempotency persistence is atomic.
- The 24-hour retry window is configured separately from expired-key metadata retention.
- `helpdesk.idempotency.retry-window` defaults to 24 hours.
- `helpdesk.idempotency.expired-key-metadata-retention` defaults to 30 days after `expiresAt`.
- API endpoints use `/api/v1`.
- Sensitive data and internal implementation details must not be exposed.

## 16. Non-Functional Requirements

- Authentication is mandatory for creation and retrieval.
- Authenticated HTTP Basic communication is HTTPS-only.
- Authorization is enforced at API and service layers.
- Employee ownership prevents cross-user retrieval.
- Passwords are never stored in plaintext.
- Public ticket IDs are globally unique within a year.
- Database constraints enforce public ticket ID uniqueness.
- Ticket creation prevents partial ticket and idempotency state.
- Ticket and idempotency records commit or roll back together within one transaction.
- Database unavailability returns HTTP 503.
- Unexpected failures return HTTP 500.
- Authentication remains extensible for future JWT or OAuth2 integration.
- Idempotency and expiry metadata remain reliable across application restarts.
- Expired-key metadata is retained for 30 days after `expiresAt` by default.
- Key cleanup is never performed before expiry of the retry window.

## 17. Remaining Technical Ambiguities

1. PostgreSQL sequence names and the exact year-specific sequence initialization procedure.
2. Employee and role database schema.
3. Exact Spring Security role-loading implementation.
4. Exact `requesterId` representation.
5. Database timestamp storage type and precision.
6. Idempotency database schema and uniqueness constraint implementation.
7. HTTP Basic Authentication realm and challenge header details.
8. HTTPS termination and certificate configuration.
9. Exact expired-key metadata cleanup or archival mechanism after the configurable retention period.
