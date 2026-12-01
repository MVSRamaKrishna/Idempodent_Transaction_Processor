package com.assessment.txn.ingestion;

import com.assessment.txn.domain.TransactionPayload;

/** One request as read from a source: the idempotency key (may be null) and its raw payload. */
public record IncomingRequest(String requestId, TransactionPayload payload) {}
