package com.assessment.txn;

import com.assessment.txn.domain.TransactionPayload;

final class TestSupport {
    private TestSupport() {}

    static TransactionPayload tx(String txnId, int seq, String account, String type, String amount) {
        return new TransactionPayload(null, txnId, Integer.toString(seq), account, type, amount, "USD", null);
    }
}
