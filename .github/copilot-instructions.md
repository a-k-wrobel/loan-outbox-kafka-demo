# Project structure and intended workflow

- `loan-service`: Owns loan state and the disbursement API. It validates requests and, in one database transaction, records the pending transaction, reserves the loan amount, and writes an outbox event. The outbox publishes disbursement requests to Kafka. After receiving a result event, `loan-service` finalizes or compensates the transaction and updates the loan state.
- `core-banking-simulator`: Consumes disbursement requests from Kafka, records transfers idempotently by transaction ID, and publishes a result event for `loan-service`.

Current implementation status: outbox publishing is implemented. The Kafka consumer and result-event publishing in `core-banking-simulator`, and result-event handling in `loan-service`, are planned but not yet implemented.

# Technology stack

- Java toolchain 25, Spring Boot 4.2.1, and the Gradle Wrapper.
- Spring Data JPA/Hibernate and Spring for Apache Kafka.
- PostgreSQL 16 (`postgres:16-alpine`).
- Kafka uses `apache/kafka:latest`; keep `latest` unless explicitly asked to change it.

# Copilot instructions

- Inspect the relevant module, implementation, schema, and tests before editing.
- Keep changes focused and follow existing Java, Spring Boot, and Gradle patterns.
- Keep JPA entities, repositories, SQL schema, and database queries consistent.
- Keep loan state changes and outbox writes in the same database transaction.
- Preserve idempotency guarantees, database constraints, and locking around shared loan limits.
- Do not publish Kafka messages directly from the loan transaction; use the outbox.
- Add focused tests for behavior changes, especially transaction and concurrency behavior.
- Run the smallest relevant Gradle test task and report its result.
- Avoid new dependencies and broad refactors unless the task requires them.
- Do not perform destructive database, Docker-volume, or financial-state operations without explicit approval.
