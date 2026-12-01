package com.assessment.txn.domain;

import java.math.BigDecimal;

/** Pure posting rules: how a transaction moves a balance. No I/O. */
public final class PostingRules {
    private PostingRules() {}

    public static BigDecimal signed(TransactionType type, BigDecimal amount) {
        return switch (type) {
            case CREDIT -> amount;
            case DEBIT -> amount.negate();
            case REVERSAL -> throw new IllegalArgumentException("reversal sign depends on the original entry");
        };
    }

    public static BigDecimal reverse(BigDecimal originalSigned) { return originalSigned.negate(); }
}
