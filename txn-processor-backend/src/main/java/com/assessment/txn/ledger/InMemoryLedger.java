package com.assessment.txn.ledger;

import com.assessment.txn.domain.PostingRules;
import com.assessment.txn.domain.ReasonCode;
import com.assessment.txn.domain.TransactionType;
import com.assessment.txn.domain.ValidatedTransaction;
import com.assessment.txn.exception.LedgerBusinessException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory system of record. The commit of (entry + balance + reversal marker) is atomic per account
 * (one lock per account), and re-posting a known transactionId returns ALREADY_APPLIED.
 */
public class InMemoryLedger implements LedgerGateway {

    private final ConcurrentHashMap<String, LedgerEntry> entries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, BigDecimal> balances = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> currencies = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> reversedBy = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();

    @Override
    public LedgerResult post(ValidatedTransaction tx) {
        if (entries.containsKey(tx.transactionId())) return LedgerResult.ALREADY_APPLIED;
        Object lock = locks.computeIfAbsent(tx.accountId(), k -> new Object());
        synchronized (lock) {
            if (entries.containsKey(tx.transactionId())) return LedgerResult.ALREADY_APPLIED;

            String known = currencies.get(tx.accountId());
            if (known != null && !known.equals(tx.currency())) {
                throw new LedgerBusinessException(ReasonCode.CURRENCY_MISMATCH, "currency differs from the account currency");
            }
            BigDecimal balance = balances.getOrDefault(tx.accountId(), BigDecimal.ZERO.setScale(2));

            BigDecimal delta;
            String reversalOf = null;
            if (tx.type() == TransactionType.REVERSAL) {
                LedgerEntry orig = entries.get(tx.reversalOf());
                if (orig == null) throw new LedgerBusinessException(ReasonCode.REVERSAL_TARGET_NOT_FOUND, "original transaction not found");
                if (!orig.accountId().equals(tx.accountId())) throw new LedgerBusinessException(ReasonCode.REVERSAL_ACCOUNT_MISMATCH, "original belongs to another account");
                if (orig.type() == TransactionType.REVERSAL) throw new LedgerBusinessException(ReasonCode.REVERSAL_INVALID, "a reversal cannot be reversed");
                if (reversedBy.containsKey(orig.transactionId())) throw new LedgerBusinessException(ReasonCode.ALREADY_REVERSED, "original already reversed");
                if (orig.signedAmount().abs().compareTo(tx.amount()) != 0) throw new LedgerBusinessException(ReasonCode.REVERSAL_AMOUNT_MISMATCH, "amount differs from the original");
                delta = PostingRules.reverse(orig.signedAmount());
                reversalOf = orig.transactionId();
            } else {
                delta = PostingRules.signed(tx.type(), tx.amount());
            }

            BigDecimal next = balance.add(delta);
            if (next.signum() < 0) throw new LedgerBusinessException(ReasonCode.INSUFFICIENT_FUNDS, "insufficient funds");

            // ---- atomic commit (guarded by the account lock) ----
            entries.put(tx.transactionId(), new LedgerEntry(tx.transactionId(), tx.accountId(), tx.type(), delta,
                    tx.currency(), next, Instant.now(), reversalOf));
            balances.put(tx.accountId(), next);
            currencies.putIfAbsent(tx.accountId(), tx.currency());
            if (reversalOf != null) reversedBy.put(reversalOf, tx.transactionId());
            return LedgerResult.APPLIED;
        }
    }

    @Override public Collection<LedgerEntry> entries() { return entries.values(); }
    @Override public Map<String, BigDecimal> balances() { return new TreeMap<>(balances); }
}
