package com.assessment.txn.exception;

/** Retryable downstream failure (timeout, lost ack, outage). Never carries input data. */
public class LedgerTransientException extends RuntimeException {
    public LedgerTransientException(String message) { super(message); }
}
