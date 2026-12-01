# Idempotent Background Transaction Processing Service

**FDE L2 Practical Assessment | Java 17 | SpringBoot 3.5 | Maven | Jackson | JUnit 5 | Angular 20**

## 1. Project Overview

The Idempotent Background Transaction Processing Service is a Java-based background processing system designed to process financial transaction requests reliably, even when requests arrive duplicated, out of order, or encounter transient downstream failures.

The primary objective is to guarantee **exactly-once business effect** while ensuring that every incoming request reaches a clear processing status and the execution produces a comprehensive operational report.

The application supports:

- Duplicate request detection and idempotent processing.
- Transaction-level business key validation.
- Sequence-based transaction ordering.
- Background processing with configurable workers.
- Retry handling with exponential backoff and jitter.
- Recovery from transient downstream failures.
- Atomic ledger posting and balance updates.
- Transaction reversal handling.
- Processing status tracking and audit history.
- Reconciliation between processing state and ledger entries.
- Structured JSON-lines logging and operational metrics.
- REST API integration.
- Optional Angular-based browser testing console.

### Key Design Principle

Exactly-once delivery cannot generally be guaranteed across independent systems without additional coordination.

This solution provides **exactly-once effect** through atomic idempotency claims and an idempotent ledger, ensuring that retries or duplicate deliveries do not result in duplicate financial postings.

---

## 2. Technology Stack

| Component | Technology |
|---|---|
| Programming Language | Java 17 |
| Build Tool | Apache Maven 3.8+ |
| JSON Processing | Jackson |
| Unit Testing | JUnit 5 |
| Backend HTTP Server | JDK Built-in HttpServer |
| Frontend | Angular 20 |
| Frontend Language | TypeScript |
| Package Manager | npm |
| Architecture | Layered / Ports and Adapters |
| Persistence | In-memory state store and ledger |
| Messaging | In-process background work queue |

**Important:** The backend does not require Spring Boot, Spring Framework, an external database, or a message broker. It uses Java 17 and the JDK HTTP server.

---

## 3. Business Requirements

The application addresses the following transaction-processing challenges.

| Concern | Solution |
|---|---|
| Idempotency | Atomic request ID and transaction ID claims |
| Duplicate Requests | Detects repeated request IDs and transaction payloads |
| Payload Conflicts | Rejects the same transaction ID with different payloads |
| Out-of-Order Requests | Sequence-based ordering |
| Sequence Gaps | Parks future transactions as PENDING |
| Retry Handling | Exponential backoff with jitter |
| Lost Acknowledgement | Idempotent ledger prevents duplicate posting |
| Failure Isolation | Individual failures do not stop batch processing |
| Transaction Consistency | Atomic ledger entry, balance and reversal marker |
| Recovery | Operator-triggered replay of retryable failures |
| Reconciliation | Compares transaction state against ledger entries |
| Observability | Structured events, metrics and processing reports |

---

## 4. System Architecture

The application follows a modular architecture with clear separation of
