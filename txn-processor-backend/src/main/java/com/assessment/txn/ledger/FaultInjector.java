package com.assessment.txn.ledger;

import com.assessment.txn.exception.LedgerTransientException;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simulated transient downstream faults. Spec: {@code TXN-1:FAIL_AFTER_APPLY*5,TXN-2:FAIL_BEFORE_APPLY}.
 * FAIL_AFTER_APPLY posts to the ledger and then "loses the acknowledgement".
 */
public class FaultInjector {

    public enum Mode { FAIL_BEFORE_APPLY, FAIL_AFTER_APPLY }

    private static final class Fault {
        final Mode mode;
        final AtomicInteger remaining;
        Fault(Mode mode, int count) { this.mode = mode; this.remaining = new AtomicInteger(count); }
    }

    private final ConcurrentHashMap<String, Fault> faults = new ConcurrentHashMap<>();

    /** Replaces the active faults. Throws IllegalArgumentException (safe message) on a bad spec. */
    public void configure(String spec) {
        Map<String, Fault> parsed = new HashMap<>();
        if (spec != null && !spec.isBlank()) {
            for (String part : spec.split(",")) {
                String[] kv = part.trim().split(":");
                if (kv.length != 2 || kv[0].isBlank()) throw new IllegalArgumentException("invalid fault spec, expected TXN:MODE[*N]");
                String[] modeCount = kv[1].trim().split("\\*");
                Mode mode;
                try {
                    mode = Mode.valueOf(modeCount[0].trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("invalid fault mode, use FAIL_BEFORE_APPLY or FAIL_AFTER_APPLY");
                }
                int count = 1;
                if (modeCount.length == 2) {
                    try {
                        count = Integer.parseInt(modeCount[1].trim());
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("invalid fault count");
                    }
                    if (count < 1 || count > 1000) throw new IllegalArgumentException("fault count must be 1..1000");
                } else if (modeCount.length > 2) {
                    throw new IllegalArgumentException("invalid fault spec, expected TXN:MODE[*N]");
                }
                parsed.put(kv[0].trim(), new Fault(mode, count));
            }
        }
        faults.clear();
        faults.putAll(parsed);
    }

    public void clear() { faults.clear(); }

    public void before(String transactionId) { fire(transactionId, Mode.FAIL_BEFORE_APPLY, "simulated failure before apply"); }
    public void after(String transactionId) { fire(transactionId, Mode.FAIL_AFTER_APPLY, "simulated lost acknowledgement"); }

    private void fire(String txnId, Mode mode, String message) {
        Fault f = faults.get(txnId);
        if (f != null && f.mode == mode && f.remaining.getAndUpdate(n -> n > 0 ? n - 1 : 0) > 0) {
            throw new LedgerTransientException(message);
        }
    }
}
