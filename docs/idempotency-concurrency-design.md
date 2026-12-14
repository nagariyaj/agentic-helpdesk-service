# Idempotency and Concurrency Design

## 1. Purpose

Define the transaction and concurrency contract for creating IT helpdesk tickets with globally unique idempotency keys.

This design implements the approved requirements and architecture. It introduces no new business behavior.

## 2. Core guarantees

1. A ticket and its idempotency record must commit atomically.
2. A global idempotency key can produce at most one committed ticket.
3. The same employee submitting the same normalized payload within the retry window receives the original ticket.
4. Reusing a key with a different payload or by another employee returns HTTP 409.
5. An expired key returns HTTP 409.
6. A losing concurrent request must not allocate another public ticket ID.
7. Ticket creation and idempotency persistence must use the same database transaction.
8. The database remains the final authority for uniqueness and referential integrity.

## 3. Transaction and isolation strategy

- Database: PostgreSQL.
- Isolation level: READ COMMITTED.
- Locking: PostgreSQL transaction-level advisory lock.
- Lock scope: One global idempotency key.
- Lock lifetime: Until the transaction commits or rolls back.

The advisory lock is acquired before looking up an existing idempotency record.

A deterministic 64-bit lock identifier is derived from the canonical UUID representation using PostgreSQL `hashtextextended` with a fixed seed.

Hash collisions may serialize unrelated keys unnecessarily, but must never affect correctness. The globally unique UUID remains the actual idempotency identity.

The lock acquisition, existing-record lookup, ticket insertion, and idempotency insertion must execute within the same transaction.

## 4. New ticket creation sequence

For a request with no existing idempotency record:

1. Validate the request DTO and UUID header.
2. Normalize subject, description, category, and priority.
3. Calculate the canonical SHA-256 payload hash.
4. Resolve the authenticated employee from Spring Security.
5. Begin the database transaction.
6. Acquire the transaction-level advisory lock for the idempotency key.
7. Look up the idempotency record.
8. If no record exists, allocate the annual public ticket ID.
9. Create the ticket with:
   - Authenticated employee as requester.
   - Initial status `OPEN`.
   - Backend-generated UTC timestamp.
   - Identical initial `createdAt` and `updatedAt`.
10. Insert the ticket.
11. Insert the idempotency record with:
    - Global UUID key.
    - Employee ownership.
    - Canonical payload hash.
    - Ticket reference.
    - `createdAt`.
    - `expiresAt`.
    - `metadataRetainUntil`.
    - Effective retry and retention durations.
12. Commit both records together.
13. Return HTTP 201 with the original ticket and `Location` header.

If any persistence operation fails, the transaction must roll back both records.

## 5. Existing-key resolution

After acquiring the advisory lock, inspect the existing idempotency record.

| Condition | Result |
|---|---|
| Key belongs to another employee | HTTP 409 |
| Same employee, different payload hash | HTTP 409 |
| Retry window expired | HTTP 409 |
| Same employee, matching payload, before expiry | HTTP 200 with original ticket |
| No existing record | Continue ticket creation |

The retry window is valid only when:

`currentTime < expiresAt`

At the exact expiry boundary, the key is expired.

A retry must not modify the original ticket, timestamps, or idempotency metadata.

## 6. Concurrent request behavior

For two simultaneous requests using the same key:

1. Request A acquires the advisory lock.
2. Request B waits for the same lock.
3. Request A creates the ticket and idempotency record.
4. Request A commits and releases the lock.
5. Request B acquires the lock.
6. Under READ COMMITTED, Request B performs a new lookup and sees the committed record.
7. Request B resolves to HTTP 200 or HTTP 409 according to ownership, payload, and expiry rules.

The losing request must not allocate another ticket ID or insert another ticket.

## 7. Defensive unique-constraint recovery

Database uniqueness constraints remain mandatory even with advisory locking.

If an unexpected idempotency-key uniqueness conflict occurs:

1. Allow the losing transaction to roll back completely.
2. Do not continue querying inside the failed transaction.
3. Start a separate bounded read transaction.
4. Read the committed idempotency record.
5. Resolve ownership, payload hash, and expiry.
6. Return HTTP 200 for a matching valid retry or HTTP 409 for a conflict.

Only an idempotency-key uniqueness conflict should enter this recovery path. Other database constraint violations must follow their appropriate error handling.

Recovery must never insert another ticket or allocate another public ID.

## 8. Database integrity requirements

The following database constraints remain authoritative:

- Global primary key on `idempotency_key`.
- Non-null unique ticket reference in the idempotency record.
- Foreign key from the idempotency record to the ticket.
- Composite ownership foreign key ensuring the idempotency employee matches the ticket requester.
- Unique public ticket ID.
- Payload hash format constraint.
- Positive retry and retention duration constraints.
- Timestamp consistency constraints.

## 9. Transaction boundaries and implementation rules

- Advisory lock acquisition must occur inside the transaction that performs the lookup and creation.
- Do not release the lock before commit.
- Do not use an in-memory lock as the primary concurrency mechanism.
- Do not perform a find-then-insert sequence without coordination.
- Do not allocate a public ticket ID before checking for an existing key.
- Do not retry a failed transaction internally unless the complete transaction boundary is restarted.
- Keep transactions short.
- Use a separate transaction for loser recovery.
- Use the injected UTC clock for expiry calculations.

## 10. Required verification

Implementation and integration tests must establish:

1. Ticket and idempotency records commit together.
2. Failure during either insert rolls back both records.
3. Concurrent matching requests create exactly one ticket.
4. Matching concurrent loser returns HTTP 200 and the original `Location`.
5. Different payload returns HTTP 409.
6. Different employee using the same key returns HTTP 409.
7. Expiry at the exact boundary returns HTTP 409.
8. Losing requests do not allocate additional public ticket IDs.
9. Concurrent allocations using different keys produce unique public IDs.
10. Unexpected uniqueness conflicts recover only after rollback and in a separate transaction.

## 11. Implementation dependencies

This design governs:

- IMP-014: Canonical payload hashing.
- IMP-015: Idempotency key lifecycle.
- IMP-016: Concurrent winner/loser resolution.
- IMP-018: Annual ticket ID generation.
- IMP-013: Ticket creation service.
- IMP-024: Concurrency and rollback testing.

**Decision:** PostgreSQL transaction-level advisory locking is the primary coordination mechanism. Database uniqueness constraints and separate-transaction recovery provide defensive integrity guarantees.