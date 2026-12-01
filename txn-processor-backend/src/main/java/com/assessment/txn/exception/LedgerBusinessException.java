package com.assessment.txn.exception;

import com.assessment.txn.domain.ReasonCode;

/** Permanent business rejection (insufficient funds, currency mismatch...). Not retried. */
public class LedgerBusinessException extends RuntimeException {
    private final ReasonCode reason;
    public LedgerBusinessException(ReasonCode reason, String message) {
        super(message);
        this.reason = reason;
    }
    public ReasonCode getReason() { return reason; }
}
