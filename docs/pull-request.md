# Pull Request: Helpdesk Service MVP

## Pull Request Details

- **Repository:** `nagariyaj/agentic-helpdesk-service`
- **PR:** [#1 - Implement Agentic Helpdesk ticketing backend](https://github.com/nagariyaj/agentic-helpdesk-service/pull/1)
- **Title:** `Implement Agentic Helpdesk ticketing backend`
- **Head branch:** `feature/helpdesk-requirements`
- **Base branch:** `main`
- **Head commit:** `d734f57da63e61608aec9a4582858d7d7989e5e3`
- **State:** Open
- **Merge status:** Not merged

## Objective and Scope

Add the Helpdesk Service MVP backend for authenticated ticket creation and retrieval. The change implements the approved REST API, PostgreSQL persistence, Flyway migrations, HTTP Basic authentication, role-based authorization, annual public ticket IDs, idempotency, and automated verification.

The PR is limited to ticket creation and retrieval. It does not add ticket assignment, status transitions, resolution workflows, attachments, dashboards, reporting, or a frontend UI.

## Main Implemented Capabilities

- `POST /api/v1/tickets` creates tickets for authenticated `ROLE_EMPLOYEE` and `ROLE_SUPPORT_ENGINEER` principals.
- `GET /api/v1/tickets/{ticketId}` retrieves an owned employee ticket or any existing ticket for a support engineer.
- Valid submissions receive `201 Created` and a public `Location` header; idempotent retries return `200 OK` with the original ticket and Location header.
- Public IDs use `HD-YYYY-NNNNNN` and PostgreSQL annual sequences.
- Request fields are trimmed or normalized, validated, persisted, and returned in their approved formats.
- Standardized JSON error handling covers validation, authentication, authorization, ticket access, idempotency, HTTP protocol, and server/database failures.

## Security and Database Design

- Database-backed HTTP Basic authentication uses BCrypt password storage.
- Missing or invalid credentials return `401`; authenticated unsupported roles return `403`.
- Plain HTTP API requests return `426` before authentication and are not redirected.
- Employee ticket ownership is derived from the authenticated principal and is database-enforced where relevant.
- Cross-employee employee retrieval is hidden as `404`.
- PostgreSQL stores tickets and idempotency records atomically in one transaction.
- Idempotency keys are globally unique and use canonical SHA-256 payload hashes.
- The default retry window is 24 hours; expired-key metadata is retained for 30 days after `expiresAt` before bounded cleanup.
- Public ticket IDs use separate annual PostgreSQL sequences, and sequence gaps after rollback are accepted.
- The 2027 annual ticket sequence is provisioned through the Flyway migration V2__create_ticket_id_seq_2027.sql. Future annual sequences require corresponding migrations before ticket creation in those years.

## Testing and Verification

- Local Maven `clean verify` passed **138 tests** with zero failures, zero errors, and zero skipped.
- PostgreSQL Testcontainers integration tests cover migrations, constraints, sequences, concurrent replay/conflicts, and metadata cleanup.
- Unit tests cover validation, normalization, canonical hashing, authorization, lifecycle boundaries, and response mapping.
- Security/API tests cover `401`, `403`, `404`, `409`, `426`, `500`, and `503` behavior where applicable.
- Maven packaging produced the executable JAR `target/helpdesk-service-0.0.1-SNAPSHOT.jar`.
- GitHub Actions passed after final review-fix commit `d734f57da63e61608aec9a4582858d7d7989e5e3`.
- CI runs `./mvnw -Duser.timezone=UTC clean verify`.

## Documentation and CI

- Existing requirements, architecture, implementation plan, design review, and idempotency concurrency design remain in `docs/`.
- Added project documentation includes `docs/code-review.md`, `docs/verification-report.md`, `docs/user-stories.md`, and this pull-request record.
- CI is defined by `.github/workflows/ci.yml` using Java 25 and the Maven Wrapper.

## Known Limitations

- No frontend or UI is included.
- No production deployment was performed or verified.
- The executable JAR was packaged but no separate startup/readiness smoke test was run.
- Future annual ticket sequences require explicit migrations before tickets are created for that year.
- The verified test suite covers the MVP and PostgreSQL integration scenarios documented in the repository, but it does not establish exhaustive coverage of every future or production operating condition.

## Reviewer Notes and Operational Considerations

- Confirm that Java 25, Docker/Testcontainers support, PostgreSQL, and Maven Wrapper availability are present in the target CI or execution environment.
- Review the 24-hour retry-window and 30-day metadata-retention defaults and deployment-specific overrides.
- Ensure annual sequences are provisioned before the corresponding year is used.
- A JAR startup/readiness check should be added separately if runtime smoke verification becomes a release requirement.
- No merge, approval, reviewer, or deployment status should be inferred beyond the actual open PR state.
