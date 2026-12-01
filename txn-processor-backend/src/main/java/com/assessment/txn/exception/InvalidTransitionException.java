package com.assessment.txn.exception;

import com.assessment.txn.domain.TransactionStatus;

public class InvalidTransitionException extends IllegalStateException {
    public InvalidTransitionException(TransactionStatus from, TransactionStatus to) {
        super("Illegal status transition " + from + " -> " + to);
    }
}
