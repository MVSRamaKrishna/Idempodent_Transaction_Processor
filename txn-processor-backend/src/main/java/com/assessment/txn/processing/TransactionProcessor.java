package com.assessment.txn.processing;

import com.assessment.txn.domain.ReasonCode;
import com.assessment.txn.domain.TransactionRecord;
import com.assessment.txn.exception.LedgerBusinessException;
import com.assessment.txn.exception.LedgerTransientException;
import com.assessment.txn.ledger.LedgerGateway;
import com.assessment.txn.ledger.LedgerResult;
import com.assessment.txn.observability.EventLog;
import com.assessment.txn.observability.Metrics;
import com.assessment.txn.ordering.Sequencer;
import com.assessment.txn.store.TransactionStateStore;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Processes one record: post to the idempotent ledger, then PROCESSED, RETRY_PENDING (backoff) or FAILED.
 * Every outcome is isolated: nothing thrown here can stop the batch.
 */
@Component
public class TransactionProcessor {
    private final TransactionStateStore store;
    private final LedgerGateway ledger;
    private final Sequencer sequencer;
    private final WorkQueue queue;
    private final RetryPolicy retry;
    private final EventLog events;
    private final Metrics metrics;

    public TransactionProcessor(TransactionStateStore store, LedgerGateway ledger, Sequencer sequencer,
                                WorkQueue queue, RetryPolicy retry, EventLog events, Metrics metrics) {
        this.store = store;
        this.ledger = ledger;
        this.sequencer = sequencer;
        this.queue = queue;
        this.retry = retry;
        this.events = events;
        this.metrics = metrics;
    }

    public void process(long recordId) {
        TransactionRecord rec = store.findById(recordId).orElse(null);
        if (rec == null || !rec.tryBeginAttempt()) return;     // stale or duplicate scheduling: ignore
        metrics.increment("process.attempts");
        events.log("PROCESSING", rec, null);

        try {
            LedgerResult result = ledger.post(rec.getTransaction());
            if (result == LedgerResult.ALREADY_APPLIED) {
                metrics.increment("process.already_applied");
                rec.markProcessed("ledger: already applied (idempotent retry)");
            } else {
                metrics.increment("process.applied");
                rec.markProcessed("applied");
            }
            events.log("PROCESSED", rec, result.name());
            terminal(rec);
        } catch (LedgerTransientException e) {
            onTransient(rec);
        } catch (LedgerBusinessException e) {
            metrics.increment("process.failed_business");
            rec.markFailed(e.getReason(), e.getMessage());
            events.log("FAILED", rec, "business rule");
            terminal(rec);
        } catch (RuntimeException e) {                          // unexpected: isolate, never leak the message
            metrics.increment("process.internal_error");
            rec.markFailed(ReasonCode.INTERNAL_ERROR, "unexpected internal error");
            events.log("FAILED", rec, e.getClass().getSimpleName());
            terminal(rec);
        }
    }

    private void onTransient(TransactionRecord rec) {
        if (retry.canRetry(rec.attemptsInRun())) {
            Duration delay = retry.delay(rec.attemptsInRun());
            metrics.increment("process.retries");
            rec.scheduleRetry("transient failure, retry in " + delay.toMillis() + " ms");
            events.log("RETRY_SCHEDULED", rec, "delayMs=" + delay.toMillis());
            queue.submit(rec.getId(), delay);                   // head stays in flight: later sequences wait
        } else {
            metrics.increment("process.exhausted");
            rec.markFailed(ReasonCode.RETRY_EXHAUSTED, "downstream still failing after " + rec.attemptsInRun() + " attempts");
            events.log("FAILED", rec, "retries exhausted");
            terminal(rec);
        }
    }

    /** Record reached a terminal state: let the sequencer move the cursor and release the next head. */
    private void terminal(TransactionRecord rec) {
        for (TransactionRecord next : sequencer.onTerminal(rec)) queue.submit(next.getId());
    }
}
