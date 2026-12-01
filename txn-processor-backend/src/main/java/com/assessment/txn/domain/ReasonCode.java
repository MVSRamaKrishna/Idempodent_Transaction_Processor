package com.assessment.txn.domain;

public enum ReasonCode {
    VALIDATION_FAILED(false),
    IDEMPOTENCY_CONFLICT(false),
    SEQUENCE_CONFLICT(false),
    INSUFFICIENT_FUNDS(false),
    CURRENCY_MISMATCH(false),
    REVERSAL_TARGET_NOT_FOUND(false),
    REVERSAL_ACCOUNT_MISMATCH(false),
    REVERSAL_AMOUNT_MISMATCH(false),
    REVERSAL_INVALID(false),
    ALREADY_REVERSED(false),
    RETRY_EXHAUSTED(true),
    INTERNAL_ERROR(true);

    private final boolean retryable;
    ReasonCode(boolean retryable) { this.retryable = retryable; }
    public boolean isRetryable() { return retryable; }
}
