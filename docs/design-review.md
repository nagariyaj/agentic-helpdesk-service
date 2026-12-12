# Independent Architecture Design Review

## Review Scope

This review independently assessed `docs/architecture.md` against `docs/requirements.md`, focusing on SOLID responsibilities, database and transaction boundaries, security and authorization, API behavior and errors, performance, testability, and maintainability.

Previously resolved architecture findings were rechecked. No new critical issues remain.

## Findings and Severity

### Major

1. **Successful idempotent retries may omit the original ticket Location header**

The architecture defined `200 OK` for idempotent retries but did not explicitly require the response to include the original ticket's `Location` header.

### Major

2. **Spring Security failures may bypass the standardized error envelope**

Authentication and authorization failures handled by Spring Security could return framework-specific responses instead of the application's standardized JSON format. Plain HTTP handling also required explicit alignment.

### Minor

3. **Employee-role join integrity was not explicit**

The employee-role many-to-many relationship required explicit composite-key and foreign-key constraints.

### Minor

4. **Idempotency employee ownership was not database-enforced**

The architecture did not explicitly enforce that an idempotency record's employee matches the ticket requester's employee.

### Minor

5. **Forwarded HTTPS trust was too broad**

The architecture did not restrict forwarded protocol headers to explicitly configured trusted proxy networks or reject conflicting or untrusted header values.

## Accepted Recommendations

The following recommendations were accepted:

- Require `Location: /api/v1/tickets/{ticketId}` for every successful idempotent retry, including concurrent loser resolution.
- Configure custom Spring Security `AuthenticationEntryPoint`, `AccessDeniedHandler`, and plain-HTTP protocol handling using the standardized JSON error response.
- Use a composite primary key and foreign keys for the employee-role join table.
- Use a composite foreign key to ensure idempotency ownership matches ticket requester ownership, avoiding a trigger.
- Restrict forwarded HTTPS headers to an explicit proxy allowlist and reject conflicts or untrusted forwarded protocol information.

## Resolution Details

`docs/architecture.md` now documents:

- The original ticket's relative `Location` header for normal and concurrent-loser idempotent retries.
- Custom `AuthenticationEntryPoint` and `AccessDeniedHandler` behavior for `401` and `403`.
- A pre-authentication plain-HTTP filter response for `426`.
- A shared standardized JSON error envelope for controller and Spring Security failures.
- `employee_role(employee_id, role_id)` composite primary key and foreign keys.
- A uniqueness-protected `(ticket.id, ticket.requester_id)` ticket key and a composite foreign key from idempotency `(ticket_id, employee_id)`.
- Explicit trusted proxy network handling for forwarded HTTPS headers.
- Rejection or nonacceptance of conflicting and untrusted forwarded protocol headers.

## Final Design Approval Status

**Approved**, subject to implementation verification through PostgreSQL constraints, Spring Security tests, HTTPS/proxy tests, and concurrent idempotency integration tests.
