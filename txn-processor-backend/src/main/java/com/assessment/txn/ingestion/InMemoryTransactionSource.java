package com.assessment.txn.ingestion;

import java.util.List;

public class InMemoryTransactionSource implements TransactionSource {
    private final List<IncomingRequest> items;
    public InMemoryTransactionSource(List<IncomingRequest> items) { this.items = List.copyOf(items); }
    @Override public List<IncomingRequest> readAll() { return items; }
}
