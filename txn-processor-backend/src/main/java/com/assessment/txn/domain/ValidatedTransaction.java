package com.assessment.txn.domain;

import java.math.BigDecimal;

/** A request that passed validation. Amount is normalised to scale 2. */
public record ValidatedTransaction(
        String transactionId,
        long sequenceNumber,
        String accountId,
        TransactionType type,
        BigDecimal amount,
        String currency,
        String reversalOf) {

    /** Canonical text used for the payload fingerprint (business key). */
    public String canonical() {
        return String.join("|", transactionId, Long.toString(sequenceNumber), accountId, type.name(),
                amount.stripTrailingZeros().toPlainString(), currency, reversalOf == null ? "" : reversalOf);
    }
}
