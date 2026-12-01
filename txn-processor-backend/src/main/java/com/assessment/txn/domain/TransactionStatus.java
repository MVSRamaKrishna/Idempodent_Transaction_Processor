package com.assessment.txn.domain;

/** RECEIVED -> PENDING -> PROCESSING -> PROCESSED | RETRY_PENDING -> ... | FAILED, plus DUPLICATE. */
public enum TransactionStatus {
    RECEIVED, PENDING, PROCESSING, PROCESSED, RETRY_PENDING, FAILED, DUPLICATE;

    public boolean canMoveTo(TransactionStatus next) {
        return switch (this) {
            case RECEIVED -> next == PENDING || next == FAILED || next == DUPLICATE;
            case PENDING -> next == PROCESSING || next == FAILED;
            case PROCESSING -> next == PROCESSED || next == RETRY_PENDING || next == FAILED;
            case RETRY_PENDING -> next == PROCESSING || next == FAILED;
            case FAILED -> next == RETRY_PENDING;          // operator replay only
            case PROCESSED, DUPLICATE -> false;
        };
    }

    /** Terminal for sequencing purposes: the ordering cursor may move past it. */
    public boolean isTerminal() {
        return this == PROCESSED || this == FAILED || this == DUPLICATE;
    }
}
