package com.assessment.txn.domain;

import com.assessment.txn.exception.InvalidTransitionException;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Mutable processing state of one request. All mutations are synchronised and lifecycle-checked. */
public class TransactionRecord {
    private final long id;
    private final String requestId;
    private final TransactionPayload payload;
    private final Instant createdAt = Instant.now();
    private final List<HistoryEntry> history = new CopyOnWriteArrayList<>();

    private volatile ValidatedTransaction transaction;
    private volatile String fingerprint;
    private volatile Long sequenceHint;
    private volatile TransactionStatus status = TransactionStatus.RECEIVED;
    private volatile int attempts;
    private volatile int attemptBase;
    private volatile ReasonCode reason;
    private volatile String errorMessage;
    private volatile Long duplicateOf;
    private volatile Instant updatedAt = createdAt;

    public TransactionRecord(long id, String requestId, TransactionPayload payload) {
        this.id = id;
        this.requestId = requestId;
        this.payload = payload;
        history.add(new HistoryEntry(TransactionStatus.RECEIVED, createdAt, "received"));
    }

    public synchronized void attachValid(ValidatedTransaction tx, String fp) {
        this.transaction = tx;
        this.fingerprint = fp;
        this.sequenceHint = tx.sequenceNumber();
    }

    public synchronized void setSequenceHint(Long hint) { this.sequenceHint = hint; }

    public synchronized void transition(TransactionStatus to, String note) {
        if (!status.canMoveTo(to)) throw new InvalidTransitionException(status, to);
        status = to;
        updatedAt = Instant.now();
        history.add(new HistoryEntry(to, updatedAt, note));
    }

    /** PENDING / RETRY_PENDING -> PROCESSING. Returns false when the record is not ready (idempotent scheduling). */
    public synchronized boolean tryBeginAttempt() {
        if (status != TransactionStatus.PENDING && status != TransactionStatus.RETRY_PENDING) return false;
        transition(TransactionStatus.PROCESSING, "attempt " + (attempts + 1));
        attempts++;
        return true;
    }

    public synchronized void markProcessed(String note) {
        transition(TransactionStatus.PROCESSED, note);
        reason = null;
        errorMessage = null;
    }

    public synchronized void markFailed(ReasonCode code, String message) {
        transition(TransactionStatus.FAILED, code.name());
        reason = code;
        errorMessage = message;
    }

    public synchronized void markDuplicate(long originalId) {
        transition(TransactionStatus.DUPLICATE, "duplicate of #" + originalId);
        duplicateOf = originalId;
    }

    public synchronized void scheduleRetry(String note) { transition(TransactionStatus.RETRY_PENDING, note); }

    /** Operator replay: only retryable FAILED records, with a fresh attempt budget. */
    public synchronized boolean prepareReplay() {
        if (status != TransactionStatus.FAILED || reason == null || !reason.isRetryable()) return false;
        transition(TransactionStatus.RETRY_PENDING, "operator replay");
        attemptBase = attempts;
        reason = null;
        errorMessage = null;
        return true;
    }

    public int attemptsInRun() { return attempts - attemptBase; }

    public long getId() { return id; }
    public String getRequestId() { return requestId; }
    public TransactionPayload getPayload() { return payload; }
    public ValidatedTransaction getTransaction() { return transaction; }
    public String getFingerprint() { return fingerprint; }
    public Long getSequence() { return transaction != null ? Long.valueOf(transaction.sequenceNumber()) : sequenceHint; }
    public TransactionStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public ReasonCode getReason() { return reason; }
    public String getErrorMessage() { return errorMessage; }
    public Long getDuplicateOf() { return duplicateOf; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<HistoryEntry> getHistory() { return List.copyOf(history); }

    /** Safe to log/report: the validated id, else the raw id only if it looks like an identifier. */
    public String transactionIdOrDash() {
        if (transaction != null) return transaction.transactionId();
        String raw = payload == null ? null : payload.transactionId();
        return Identifiers.isSafeId(raw) ? raw : "-";
    }

    public String accountOrNull() {
        if (transaction != null) return transaction.accountId();
        String raw = payload == null ? null : payload.accountId();
        return Identifiers.isSafeId(raw) ? raw : null;
    }

    public String typeOrDash() {
        return transaction != null ? transaction.type().name() : "-";
    }
}
