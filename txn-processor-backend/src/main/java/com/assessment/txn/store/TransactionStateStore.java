package com.assessment.txn.store;

import com.assessment.txn.domain.TransactionPayload;
import com.assessment.txn.domain.TransactionRecord;

import java.util.List;
import java.util.Optional;

/** Port for processing state and idempotency keys. Swap the in-memory adapter for a database in production. */
public interface TransactionStateStore {
    TransactionRecord create(String requestId, TransactionPayload payload);
    Optional<TransactionRecord> findById(long id);
    Optional<TransactionRecord> findByRequestId(String requestId);
    List<TransactionRecord> findAll();

    /** Atomic claim of an idempotency key. True when this caller won. */
    boolean claimRequestId(String requestId, long recordId);

    /** Atomic claim of the business key (transactionId). Empty when this caller won, else the existing owner. */
    Optional<BusinessClaim> claimBusinessKey(String transactionId, String fingerprint, long recordId);
}
