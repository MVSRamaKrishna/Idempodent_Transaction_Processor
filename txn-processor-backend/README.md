# Idempotent Background Transaction Processing Service (Spring Boot)

Java 17 · Spring Boot 3.2 · Maven · Jackson · JUnit 5. In-memory state store and ledger (ports/adapters, so they can be swapped).

## Layers (package `com.assessment.txn`)
| Package | Responsibility |
|---|---|
| `domain` | request/record model, validator, status lifecycle, posting rules, fingerprint (no I/O) |
| `config` | `TxnProperties` (externalised config), bean wiring, web config, admin token |
| `ingestion` | `TransactionSource` port, JSON/JSONL (NIO) + in-memory adapters, `BatchRunner` |
| `store` | `TransactionStateStore` port + in-memory adapter (idempotency keys, state) |
| `ordering` | `Sequencer`: sequence-based out-of-order handling, gap reporting |
| `ledger` | idempotent `LedgerGateway`, in-memory ledger, fault injection |
| `processing` | `IntakeService`, `TransactionProcessor`, `WorkQueue`, `BackgroundWorker`, `RetryPolicy`, `TransactionService` |
| `observability` | JSON-lines event log, metrics, report + reconciliation, masking |
| `apiserver` | REST controllers, DTOs, exception handler, admin auth, body limit |
| `exception` | typed exceptions |

## Build and run
```
cd txn-processor-backend
mvn clean package

# batch mode (report on stdout, event log on stderr)
java -jar target/txn-processor-backend.jar --txn.input=samples/transactions.json --txn.faults=TXN-2005:FAIL_AFTER_APPLY --txn.report=out/report.json --txn.exit-after-batch=true

# edge cases + operator replay after the outage clears
java -jar target/txn-processor-backend.jar --txn.input=samples/edge-cases.json "--txn.faults=TXN-3007:FAIL_AFTER_APPLY*5" --txn.replay-failed=true --txn.exit-after-batch=true

# REST API mode (binds to 127.0.0.1:8080)
TXN_ADMIN_TOKEN=choose-a-long-random-token java -jar target/txn-processor-backend.jar
```
Endpoints: `POST /transactions` (Idempotency-Key header), `GET /transactions/{receipt}`, `GET /report`, `GET /health`,
`POST /admin/replay-failed`, `POST|DELETE /admin/faults` (Bearer token).
