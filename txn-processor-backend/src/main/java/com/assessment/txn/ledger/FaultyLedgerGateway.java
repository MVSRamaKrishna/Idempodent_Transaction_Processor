package com.assessment.txn.ledger;

import com.assessment.txn.domain.ValidatedTransaction;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/** Decorator that injects transient faults around a real ledger. */
public class FaultyLedgerGateway implements LedgerGateway {
    private final LedgerGateway delegate;
    private final FaultInjector injector;

    public FaultyLedgerGateway(LedgerGateway delegate, FaultInjector injector) {
        this.delegate = delegate;
        this.injector = injector;
    }

    @Override
    public LedgerResult post(ValidatedTransaction tx) {
        injector.before(tx.transactionId());
        LedgerResult result = delegate.post(tx);
        injector.after(tx.transactionId());
        return result;
    }

    @Override public Collection<LedgerEntry> entries() { return delegate.entries(); }
    @Override public Map<String, BigDecimal> balances() { return delegate.balances(); }
}
