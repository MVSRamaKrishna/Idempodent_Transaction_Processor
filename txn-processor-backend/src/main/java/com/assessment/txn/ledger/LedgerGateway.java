package com.assessment.txn.ledger;

import com.assessment.txn.domain.ValidatedTransaction;
import com.assessment.txn.exception.LedgerBusinessException;
import com.assessment.txn.exception.LedgerTransientException;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/** Port to the system of record. Posting MUST be idempotent on transactionId. */
public interface LedgerGateway {
    /** @throws LedgerTransientException retryable; @throws LedgerBusinessException permanent */
    LedgerResult post(ValidatedTransaction tx);
    Collection<LedgerEntry> entries();
    Map<String, BigDecimal> balances();
}
