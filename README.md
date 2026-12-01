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

The application follows a modular architecture with clear separation of business logic, processing, storage, ingestion and external interfaces.

```text
                    INPUT SOURCES
                          |
              +-----------+-----------+
              |                       |
         JSON / JSONL              REST API
              |                       |
              +-----------+-----------+
                          |
                    INGESTION
                          |
                    VALIDATION
                          |
                  IDEMPOTENCY CHECK
                          |
                  SEQUENCE MANAGER
                          |
                   WORK QUEUE
                          |
                 BACKGROUND WORKERS
                          |
                 TRANSACTION PROCESSOR
                          |
                   RETRY MANAGEMENT
                          |
                    LEDGER GATEWAY
                          |
                 ATOMIC LEDGER POSTING
                          |
                 STATE STORE / BALANCE
                          |
              +-----------+-----------+
              |                       |
         OBSERVABILITY           RECONCILIATION
              |                       |
        EVENT LOGS / METRICS / PROCESSING REPORT
```

### Backend Modules

| Module | Responsibility |
|---|---|
| domain | Transaction model, validation, business rules and lifecycle |
| ingestion | JSON/JSONL input and transaction source adapters |
| store | Idempotency claims and transaction state management |
| ordering | Sequence management and out-of-order processing |
| ledger | Ledger posting, balances, reversals and fault injection |
| processing | Intake, workers, retry policy and transaction execution |
| api | REST API implementation using JDK HttpServer |
| observability | Event logging, metrics, reports and reconciliation |
| config | Externalized application configuration |
| Application.java | CLI batch execution and REST server startup |

---

## 5. Idempotency Strategy

Idempotency is implemented using two atomic claims.

### A. Request ID Idempotency

The request ID identifies an individual incoming request.

- Same request ID and same payload: returns the original request result.
- Same request ID with different payload: rejects the request.
- Concurrent duplicate requests: only one request wins the atomic claim.

### B. Transaction ID Idempotency

The transaction ID identifies the business transaction.

- Same transaction ID and same payload: classified as DUPLICATE.
- Same transaction ID with different payload: FAILED with `IDEMPOTENCY_CONFLICT`.
- A previously posted transaction cannot be posted again.

### C. Payload Fingerprinting

A deterministic payload fingerprint is used to compare transaction contents.

This prevents accidental duplicate processing and detects conflicting reuse of transaction identifiers.

### D. Atomic Ledger Protection

The ledger is independently idempotent using the transaction ID.

Even if a downstream operation succeeds but its acknowledgement is lost, the subsequent retry detects that the transaction was already applied.

This prevents duplicate balance changes.

---

## 6. Transaction Ordering

The application uses sequence-based ordering.

Each account maintains a processing cursor.

Example:

| Arrival Order | Transaction | Sequence | Initial Status |
|---|---|---:|---|
| 1 | TXN-2002 | 2 | PENDING |
| 2 | TXN-2001 | 1 | PENDING |
| 3 | TXN-2003 | 3 | PENDING |

The sequence manager ensures that transactions are applied in the correct order.

Processing rules:

1. Future sequence numbers remain PENDING.
2. Only the expected sequence can be processed.
3. The cursor advances when the head transaction reaches a terminal state.
4. Missing sequence numbers are reported as gaps.
5. Validation failures release their sequence slots.
6. Later transactions are not permanently blocked by a failed transaction.

Ordering scope is configurable.

Example:

```properties
txn.ordering-scope=ACCOUNT
```

---

## 7. Retry and Recovery Mechanism

Transient downstream failures are handled through configurable retry policies.

### Retry Strategy

The application implements:

- Exponential backoff.
- Random jitter.
- Configurable maximum attempts.
- Retryable failure classification.
- Retry exhaustion handling.
- Operator-triggered replay.

### Example: Lost Acknowledgement

Consider transaction `TXN-2005`.

1. The first attempt successfully posts the transaction to the ledger.
2. The acknowledgement is lost.
3. The processor treats the operation as a transient failure.
4. The second attempt reaches the ledger.
5. The ledger recognizes the transaction ID as already applied.
6. The processor completes successfully without another posting.

Result: One ledger entry and one balance update.

### Retry Exhaustion

If the maximum retry attempts are exhausted:

- The transaction reaches FAILED.
- A failure reason is recorded.
- The failure does not stop other transactions.
- Retryable failures can be replayed by an operator.

---

## 8. Transaction Status Lifecycle

The application maintains an explicit transaction lifecycle.

```text
RECEIVED
    |
    v
  PENDING
    |
    v
 PROCESSING
    |
    +------------------+
    |                  |
    v                  v
 PROCESSED         RETRY_PENDING
                       |
                       v
                   PROCESSING
                       |
                 +-----+-----+
                 |           |
                 v           v
              PROCESSED    FAILED
```

Additional status:

- DUPLICATE: Request or transaction already exists.

Illegal status transitions are rejected to maintain lifecycle consistency.

Every transaction maintains an audit history of its status changes.

---

## 9. Project Structure

```text
project-root/
│
├── README.md
│
├── backend/
│   ├── pom.xml
│   │
│   ├── samples/
│   │   ├── transactions.json
│   │   ├── edge-cases.json
│   │   └── output/
│   │
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/
│   │   │   │   └── com/assessment/txn/
│   │   │   │       ├── domain/
│   │   │   │       ├── ingestion/
│   │   │   │       ├── store/
│   │   │   │       ├── ordering/
│   │   │   │       ├── ledger/
│   │   │   │       ├── api/
│   │   │   │       ├── processing/
│   │   │   │       ├── observability/
│   │   │   │       ├── config/
│   │   │   │       └── Application.java
│   │   │   │
│   │   │   └── resources/
│   │   │       └── application.properties
│   │   │
│   │   └── test/
│   │       └── java/
│   │           └── com/assessment/txn/
│   │
│   └── target/
│
├── frontend/
│   ├── package.json
│   ├── angular.json
│   ├── proxy.conf.json
│   └── src/
│       └── app/
│           ├── api.service.ts
│           ├── app.component.ts
│           ├── app.component.html
│           └── app.component.css
│
└── docs/
    └── DESIGN.md
```

---

## 10. Backend Build and Execution

### Prerequisites

- JDK 17 or later.
- Maven 3.8 or later.

Verify installations:

```bash
java -version
mvn -version
```

### Step 1: Navigate to Backend

```bash
cd backend
```

### Step 2: Build the Application

```bash
mvn clean package
```

This command:

- Cleans previous build artifacts.
- Compiles application source code.
- Executes the JUnit 5 test suite.
- Packages the executable JAR.

Expected artifact:

```text
target/txn-processor.jar
```

### Step 3: Run Suggested Sample Data

```bash
java -jar target/txn-processor.jar \
  --input samples/transactions.json \
  --report out/report.json
```

### Step 4: Run Edge Cases

```bash
java -jar target/txn-processor.jar \
  --input samples/edge-cases.json \
  --faults "TXN-3007:FAIL_AFTER_APPLY*5"
```

### Step 5: Replay Failed Transactions

```bash
java -jar target/txn-processor.jar \
  --input samples/edge-cases.json \
  --faults "TXN-3007:FAIL_AFTER_APPLY*5" \
  --replay-failed
```

The replay operation clears simulated faults and retries eligible failed transactions.

---

## 11. CLI Configuration Options

| Argument | Description |
|---|---|
| `--input <file>` | JSON array or JSONL transaction input |
| `--report <file>` | Writes operational report as JSON |
| `--config <file>` | Loads external configuration |
| `--faults <spec>` | Configures simulated downstream failures |
| `--replay-failed` | Replays retryable failed transactions |
| `--quiet` | Suppresses structured event logs |

Configuration can also be supplied through JVM system properties or environment variables.

Example:

```bash
java -Dtxn.workers=8 \
     -Dtxn.ordering-scope=ACCOUNT \
     -jar target/txn-processor.jar
```

Environment variable example:

```bash
TXN_WORKERS=8
TXN_ORDERING_SCOPE=ACCOUNT
```

---

## 12. REST API Documentation

The same transaction-processing engine can run behind an HTTP API.

The REST adapter uses Java's built-in `HttpServer`, without an additional web framework.

### Start REST API

Windows PowerShell:

```powershell
$env:TXN_ADMIN_TOKEN="choose-a-long-random-token"

java -jar target/txn-processor.jar --serve --port 8080
```

The server binds to `127.0.0.1` by default.

### API Endpoints

| HTTP Method | Endpoint | Purpose |
|---|---|---|
| POST | `/transactions` | Submit transaction |
| GET | `/transactions/{receipt}` | Retrieve transaction status and history |
| GET | `/report` | Retrieve processing report |
| GET | `/health` | Liveness check |
| POST | `/admin/replay-failed` | Replay retryable failures |
| POST | `/admin/faults` | Inject simulated failures |
| DELETE | `/admin/faults` | Clear simulated failures |

### Submit Transaction

Request:

```http
POST /transactions
Content-Type: application/json
Idempotency-Key: REQ-1
```

```json
{
  "transactionId": "TXN-2001",
  "sequenceNumber": 1,
  "accountId": "ACC-201",
  "transactionType": "CREDIT",
  "amount": 100,
  "currency": "USD"
}
```

Expected response:

```text
202 Accepted
```

### Retrieve Transaction Status

```http
GET /transactions/1
```

The response contains:

- Transaction status.
- Processing attempts.
- Failure reason.
- Complete audit history.

### Retrieve Processing Report

```http
GET /report
```

Returns transaction counts, failure reasons, gaps, reconciliation results and masked account balances.

### Replay Failed Transactions

```http
POST /admin/replay-failed
Authorization: Bearer <admin-token>
```

### Inject Simulated Failures

```http
POST /admin/faults
Authorization: Bearer <admin-token>
Content-Type: application/json
```

```json
{
  "spec": "TXN-3007:FAIL_AFTER_APPLY*5"
}
```

Clear simulated failures:

```http
DELETE /admin/faults
Authorization: Bearer <admin-token>
```

### API Response Status Codes

| HTTP Status | Meaning |
|---|---|
| 200 | Duplicate request or successful query/action |
| 202 | Transaction accepted |
| 400 | Invalid request |
| 401 | Missing or invalid authentication |
| 403 | Forbidden |
| 404 | Resource not found |
| 405 | HTTP method not supported |
| 409 | Idempotency or sequence conflict |
| 413 | Payload too large |
| 415 | Unsupported content type |
| 422 | Business validation failure |
| 500 | Unexpected internal error |

---

## 13. Angular Frontend – Test Console

The optional Angular application provides a browser-based interface for manually testing REST API functionality.

### Features

- Submit individual transaction requests.
- Execute suggested sample transaction scenarios.
- Inject simulated downstream failures.
- Replay failed transactions.
- Search transaction status by receipt.
- View transaction audit history.
- Automatically refresh the processing report.
- View processing status and reconciliation information.

### Start Frontend

Open a separate terminal:

```bash
cd frontend
```

Install dependencies:

```bash
npm install
```

Start Angular:

```bash
npm start
```

Open the application:

```text
http://localhost:4200
```

The Angular development server proxies API requests to the backend running on port 8080.

No separate CORS configuration is required for this development proxy setup.

**Note:** The Angular frontend is optional and is not required to build or execute the Java backend.

---

## 14. Testing Strategy

The backend includes 72 JUnit 5 tests covering functional, integration, concurrency and recovery scenarios.

Run all tests:

```bash
mvn test
```

Run a specific test class:

```bash
mvn -Dtest=IdempotencyTest test
```

### Test Coverage

| Test Class | Coverage |
|---|---|
| SuggestedScenarioTest | End-to-end suggested assessment scenario |
| IdempotencyTest | Duplicate requests, conflicts and concurrent submissions |
| OutOfOrderTest | Sequence ordering, gaps and shuffled transactions |
| RetryAndRecoveryTest | Transient failures, lost acknowledgements and replay |
| ApiServerTest | HTTP endpoints, validation and security |
| ConcurrencyStressTest | 1,500 transactions, concurrent deliveries and fault injection |
| ValidationTest | Input validation and error handling |
| LedgerTest | Ledger posting, balance updates and reversals |
| StatusLifecycleTest | Valid and invalid transaction state transitions |
| IngestionAndObservabilityTest | JSON/JSONL ingestion, logs, masking and configuration |

### Important Test Scenarios

1. Duplicate request ID does not create another transaction.
2. Same transaction ID with a different payload is rejected.
3. Future sequence transactions remain pending until their predecessors are resolved.
4. Invalid transactions do not permanently block sequence processing.
5. Lost acknowledgement does not cause duplicate ledger posting.
6. Retry exhaustion results in FAILED status.
7. Operator replay recovers eligible failures.
8. Concurrent duplicate submissions produce exactly one effective posting.
9. Reconciliation identifies inconsistencies between transaction state and ledger entries.
10. Unexpected errors do not expose internal exception details to API consumers.

---

## 15. Operational Reporting and Observability

The application produces structured operational information.

### Processing Report

The report includes:

- Total received requests.
- Processed transaction count.
- Pending transaction count.
- Failed transaction count.
- Duplicate transaction count.
- Retry statistics.
- Failure reason breakdown.
- Sequence gaps.
- Reconciliation status.
- Masked account balances.

### Structured Event Logging

The application produces JSON-lines event logs.

Security and privacy considerations:

- Account identifiers are masked.
- Transaction amounts are not included in event logs.
- Raw request payloads are not logged.
- Internal stack traces are not returned to API clients.
- Request paths are sanitized in access logs.

### Reconciliation

Reconciliation validates consistency between the processing state store and ledger.

Expected invariant:

Every successfully processed transaction has exactly one corresponding ledger entry, and every applicable ledger entry corresponds to a successfully processed transaction.

---

## 16. Security and Production Hardening

The implementation includes several security controls:

| Area | Implementation |
|---|---|
| Payload Size | 64 KB request body limit |
| Content Type | JSON-only request handling |
| Admin Authentication | Bearer token authentication |
| Token Validation | Minimum token length |
| Token Comparison | Constant-time comparison |
| Error Handling | Uniform JSON error responses |
| Sensitive Data | Masked account identifiers |
| Logging | No raw payloads or transaction amounts |
| Access Logs | Sanitized request paths |
| Input Validation | Strict transaction field validation |

### Production Considerations

The current implementation uses in-memory storage and is designed for the assessment scope.

For production deployment, consider:

- Durable database-backed idempotency records.
- Transactional ledger persistence.
- Distributed locking or atomic database constraints.
- Durable message queues.
- Persistent retry scheduling.
- Distributed tracing and centralized metrics.
- Authentication through an enterprise identity provider.
- Encryption at rest and in transit.
- Disaster recovery and backup strategies.
- Multi-instance concurrency testing.
- Retention and audit policies.

The in-memory implementation demonstrates the core processing guarantees within a single application process. Production-grade multi-instance guarantees require durable shared state and appropriate distributed coordination.

---

## 17. Design Documentation

Detailed architecture and implementation decisions are documented separately.

```text
docs/DESIGN.md
```

The design document covers:

- Architecture and component responsibilities.
- Idempotency strategy.
- Ordering and sequence management.
- Retry and recovery mechanisms.
- Transaction consistency.
- Observability and operational reporting.
- AI usage.
- Production hardening.

---

## 18. AI-Assisted Development

AI-assisted development can support the engineering lifecycle through:

- Requirement analysis and decomposition.
- Architecture and design review.
- Test scenario identification.
- Unit test generation assistance.
- Code review and refactoring suggestions.
- Error analysis and debugging.
- Documentation generation.
- Security and edge-case review.

All AI-generated suggestions should be validated against the assessment requirements, implementation behavior and automated test results.

---

## 19. Assessment Acceptance Criteria

The implementation is intended to satisfy the following assessment objectives:

- [x] Java 17 backend implementation.
- [x] Maven-based build.
- [x] JSON and JSONL ingestion.
- [x] Request-level idempotency.
- [x] Transaction-level idempotency.
- [x] Duplicate and conflicting request detection.
- [x] Sequence-based ordering.
- [x] Out-of-order transaction handling.
- [x] Retry with exponential backoff and jitter.
- [x] Lost acknowledgement recovery.
- [x] Atomic ledger posting.
- [x] Reversal handling.
- [x] Transaction status lifecycle.
- [x] Failure isolation.
- [x] Operator-triggered replay.
- [x] Reconciliation.
- [x] Structured observability.
- [x] REST API.
- [x] JUnit 5 automated tests.
- [x] Concurrency stress testing.
- [x] Optional Angular testing console.
- [x] Architecture and design documentation.

---

## 20. Quick Start

Execute the following commands to run the complete solution.

**Terminal 1 – Backend**

```bash
cd backend

mvn clean package

java -jar target/txn-processor.jar --serve --port 8080
```

**Terminal 2 – Frontend**

```bash
cd frontend

npm install

npm start
```

Open:

```text
http://localhost:4200
```

**Backend API:**

```text
http://localhost:8080
```

**Health Check:**

```text
http://localhost:8080/health
```

---

## Conclusion

The Idempotent Background Transaction Processing Service demonstrates reliable transaction processing in an environment where duplicate deliveries, out-of-order arrivals, transient downstream failures and concurrent requests are expected.

The solution focuses on exactly-once business effect, sequence consistency, atomic ledger operations, retry and recovery, failure isolation, observability and reconciliation.

Its modular architecture separates business logic from input and transport adapters, allowing the same processing engine to support both batch execution and REST-based transaction submission.

**The result is a lightweight, testable and extensible transaction-processing solution designed for the FDE L2 practical assessment.**
