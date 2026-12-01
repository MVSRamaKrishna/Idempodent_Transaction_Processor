package com.assessment.txn.ordering;

import com.assessment.txn.domain.TransactionRecord;
import com.assessment.txn.domain.ValidatedTransaction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Sequence-based out-of-order handling. Per lane (GLOBAL or per account):
 *  - a record whose sequence is ahead of the cursor waits as PENDING;
 *  - only the head (== cursor) is handed out, one at a time;
 *  - the cursor advances only when the head reaches a terminal state, so a head that is
 *    retrying holds later sequences back;
 *  - a slot released by an invalid record is skipped so it never blocks the lane;
 *  - gaps (missing sequences with records waiting behind them) are reported.
 * All methods are synchronised on the sequencer; they never block on I/O.
 */
public class Sequencer {

    private static final class Lane {
        long next = 1;
        String inFlight;
        final TreeMap<Long, TransactionRecord> waiting = new TreeMap<>();
        final Map<Long, String> claimed = new HashMap<>();
        final Set<Long> released = new HashSet<>();
    }

    private final OrderingScope scope;
    private final Map<String, Lane> lanes = new HashMap<>();

    public Sequencer(OrderingScope scope) { this.scope = scope; }

    private String key(String accountId) { return scope == OrderingScope.GLOBAL ? "GLOBAL" : accountId; }
    private Lane lane(String key) { return lanes.computeIfAbsent(key, k -> new Lane()); }

    /** Offer a validated, PENDING record. Returns the records that may be processed now. */
    public synchronized OfferOutcome offer(TransactionRecord rec) {
        ValidatedTransaction tx = rec.getTransaction();
        Lane l = lane(key(tx.accountId()));
        long seq = tx.sequenceNumber();

        String holder = l.claimed.get(seq);
        if (holder != null && !holder.equals(tx.transactionId())) {
            return OfferOutcome.conflict("sequence number already used by another transaction");
        }
        boolean wasReleased = l.released.remove(seq);
        if (seq < l.next) {
            if (wasReleased) {                      // late replacement for a voided slot: process directly
                l.claimed.put(seq, tx.transactionId());
                return OfferOutcome.ready(List.of(rec));
            }
            return OfferOutcome.conflict("sequence number already consumed");
        }
        l.waiting.put(seq, rec);
        l.claimed.put(seq, tx.transactionId());
        return OfferOutcome.ready(advance(l));
    }

    /** An invalid record voids its slot so the lane is not blocked forever. */
    public synchronized List<TransactionRecord> release(String accountId, long sequence) {
        if (scope == OrderingScope.ACCOUNT && accountId == null) return List.of();
        Lane l = lane(key(accountId));
        if (l.claimed.containsKey(sequence) || sequence < l.next) return List.of();
        l.released.add(sequence);
        return advance(l);
    }

    /** The record reached PROCESSED / FAILED: move the cursor if it was the head. */
    public synchronized List<TransactionRecord> onTerminal(TransactionRecord rec) {
        ValidatedTransaction tx = rec.getTransaction();
        if (tx == null) return List.of();
        Lane l = lanes.get(key(tx.accountId()));
        if (l == null || !tx.transactionId().equals(l.inFlight)) return List.of();   // replay of an old record
        l.inFlight = null;
        l.next++;
        return advance(l);
    }

    private List<TransactionRecord> advance(Lane l) {
        List<TransactionRecord> ready = new ArrayList<>();
        while (l.inFlight == null) {
            if (l.released.contains(l.next)) { l.next++; continue; }
            TransactionRecord head = l.waiting.remove(l.next);
            if (head == null) break;
            l.inFlight = head.getTransaction().transactionId();
            ready.add(head);
        }
        return ready;
    }

    public synchronized List<GapInfo> gaps() {
        List<GapInfo> out = new ArrayList<>();
        lanes.forEach((key, l) -> {
            if (l.inFlight == null && !l.waiting.isEmpty()) {
                long first = l.waiting.firstKey();
                if (first > l.next) out.add(new GapInfo(key, l.next, first - 1, l.waiting.size()));
            }
        });
        return out;
    }
}
