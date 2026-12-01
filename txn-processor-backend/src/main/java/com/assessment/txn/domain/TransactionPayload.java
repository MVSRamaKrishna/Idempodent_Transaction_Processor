package com.assessment.txn.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Raw, untrusted request as received. Everything is text on purpose: garbage must reach the
 * validator as a validation error, never as a parsing crash.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TransactionPayload(
        String requestId,
        String transactionId,
        String sequenceNumber,
        String accountId,
        String transactionType,
        String amount,
        String currency,
        String reversalOf) {
}
