package com.assessment.txn.store;

/** Who owns a transactionId, and with which payload fingerprint. */
public record BusinessClaim(String fingerprint, long recordId) {}
