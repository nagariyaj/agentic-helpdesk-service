
# Helpdesk Service

A REST API for creating and retrieving employee helpdesk tickets, built as a learning project demonstrating an end-to-end Agentic Software Development Life Cycle (SDLC).

## Technology Stack

- Java 25
- Spring Boot
- Spring Security with HTTP Basic authentication
- Spring Data JPA and Hibernate
- PostgreSQL
- Flyway database migrations
- Maven
- JUnit 5 and Testcontainers
- GitHub Actions

## Key Features

- Role-based access for employees and support engineers.
- Create and retrieve helpdesk tickets through REST APIs.
- UUID-based idempotency to prevent duplicate ticket creation.
- PostgreSQL-backed transaction and concurrency handling.
- Sequential public ticket IDs.
- Input validation and standardized JSON error responses.
- Database migrations managed by Flyway.
- Automated integration tests using PostgreSQL Testcontainers.

## API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/v1/tickets` | Create a ticket |
| GET | `/api/v1/tickets/{ticketId}` | Retrieve a ticket |

Ticket creation requires an `Idempotency-Key` UUID header and HTTP Basic authentication.

## Prerequisites

- JDK 25
- Docker Desktop
- PostgreSQL
- Git

## Run Locally

Configure database credentials using environment variables:

```powershell
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="your-password"
```

Run the application:

```powershell
.\mvnw.cmd spring-boot:run
```

## Run Tests

Docker must be running because integration tests use PostgreSQL Testcontainers.

```powershell
.\mvnw.cmd "-Duser.timezone=UTC" clean verify
```

This runs the tests and Maven packaging verification.

## Continuous Integration

GitHub Actions runs the Maven test suite on pushes and pull requests.

Workflow: `.github/workflows/ci.yml`

## Project Documentation

- `docs/requirements.md` - Functional and non-functional requirements.
- `docs/architecture.md` - System architecture.
- `docs/design-review.md` - Architecture/design review.
- `docs/impl-plan.md` - Implementation plan.
- `docs/idempotency-concurrency-design.md` - Idempotency and concurrency design.
- `docs/user-stories.md` - MVP user stories and acceptance criteria.
- `docs/code-review.md` - Independent code review findings and resolutions.
- `docs/verification-report.md` - Verification scope and evidence.
- `docs/pull-request.md` - Pull request record.
