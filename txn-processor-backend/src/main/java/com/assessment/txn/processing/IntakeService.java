package com.assessment.txn.processing;

import com.assessment.txn.domain.Fingerprint;
import com.assessment.txn.domain.ReasonCode;
import com.assessment.txn.domain.RequestValidator;
import com.assessment.txn.domain.TransactionPayload;
import com.assessment.txn.domain.TransactionRecord;
import com.assessment.txn.domain.TransactionStatus;
import com.assessment.txn.domain.ValidatedTransaction;
import com.assessment.txn.domain.ValidationResult;
import com.assessment.txn.observability.EventLog;
import com.assessment.txn.observability.Metrics;
import com.assessment.txn.ordering.OfferOutcome;
import com.assessment.txn.ordering.Sequencer;
import com.assessment.txn.store.BusinessClaim;
import com.assessment.txn.store.TransactionStateStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Intake pipeline. Two claims decide duplicates:
 *  1. requestId (idempotency key): same key again returns the original record;
 *  2. transactionId + payload fingerprint (business key): same payload = DUPLICATE,
 *     different payload = IDEMPOTENCY_CONFLICT (never applied).
 * Intake is serialised so the claims, the record creation and the sequencer offer are one atomic step.
 * A request that fails validation does not burn its idempotency key and does not claim the business key.
 */
@Service
public class IntakeService {

    public enum Outcome { ACCEPTED, DUPLICATE_REQUEST, DUPLICATE_BUSINESS, IDEMPOTENCY_CONFLICT, SEQUENCE_CONFLICT, REJECTED_VALIDATION }

    public record IntakeResult(Outcome outcome, TransactionRecord record, List<String> errors) {}

    private final Object lock = new Object();
    private final TransactionStateStore store;
    private final RequestValidator validator;
    private final Sequencer sequencer;
    private final WorkQueue queue;
    private final EventLog events;
    private final Metrics metrics;

    public IntakeService(TransactionStateStore store, RequestValidator validator, Sequencer sequencer,
                         WorkQueue queue, EventLog events, Metrics metrics) {
        this.store = store;
        this.validator = validator;
        this.sequencer = sequencer;
        this.queue = queue;
        this.events = events;
        this.metrics = metrics;
    }

    public IntakeResult submit(String requestId, TransactionPayload payload) {
        synchronized (lock) {
            Optional<TransactionRecord> prior = store.findByRequestId(requestId);
            if (prior.isPresent()) {
                metrics.increment("intake.duplicate_request");
                events.log("DUPLICATE_REQUEST", prior.get(), "same idempotency key");
                return new IntakeResult(Outcome.DUPLICATE_REQUEST, prior.get(), List.of());
            }

            ValidationResult vr = validator.validate(payload);
            TransactionRecord rec = store.create(requestId, payload);
            metrics.increment("intake.received");
            events.log("RECEIVED", rec, null);

            if (!vr.valid()) {
                rec.setSequenceHint(vr.sequenceHint());
                rec.markFailed(ReasonCode.VALIDATION_FAILED, String.join("; ", vr.errors()));
                metrics.increment("intake.rejected");
                events.log("FAILED", rec, "validation");
                if (vr.sequenceHint() != null) {                           // release the slot so the lane is not blocked
                    dispatch(sequencer.release(vr.accountHint(), vr.sequenceHint()));
                }
                return new IntakeResult(Outcome.REJECTED_VALIDATION, rec, vr.errors());
            }

            ValidatedTransaction tx = vr.transaction();
            String fingerprint = Fingerprint.of(tx);
            rec.attachValid(tx, fingerprint);
            store.claimRequestId(requestId, rec.getId());

            Optional<BusinessClaim> existing = store.claimBusinessKey(tx.transactionId(), fingerprint, rec.getId());
            if (existing.isPresent()) {
                BusinessClaim c = existing.get();
                if (c.fingerprint().equals(fingerprint)) {
                    rec.markDuplicate(c.recordId());
                    metrics.increment("intake.duplicate_business");
                    events.log("DUPLICATE", rec, "same transactionId and payload");
                    return new IntakeResult(Outcome.DUPLICATE_BUSINESS, rec, List.of());
                }
                rec.markFailed(ReasonCode.IDEMPOTENCY_CONFLICT, "transactionId already used with a different payload");
                metrics.increment("intake.conflict");
                events.log("FAILED", rec, "idempotency conflict");
                return new IntakeResult(Outcome.IDEMPOTENCY_CONFLICT, rec, List.of());
            }

            rec.transition(TransactionStatus.PENDING, "accepted, waiting for its turn");
            OfferOutcome offer = sequencer.offer(rec);
            if (offer.conflict()) {
                rec.markFailed(ReasonCode.SEQUENCE_CONFLICT, offer.conflictMessage());
                metrics.increment("intake.sequence_conflict");
                events.log("FAILED", rec, "sequence conflict");
                return new IntakeResult(Outcome.SEQUENCE_CONFLICT, rec, List.of());
            }
            dispatch(offer.ready());
            return new IntakeResult(Outcome.ACCEPTED, rec, List.of());
        }
    }

    private void dispatch(List<TransactionRecord> ready) {
        for (TransactionRecord r : ready) queue.submit(r.getId());
    }
}
