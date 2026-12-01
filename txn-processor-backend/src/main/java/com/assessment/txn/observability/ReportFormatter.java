package com.assessment.txn.observability;

import com.assessment.txn.observability.ProcessingReport.RecordRow;

/** Renders the human-readable operational report printed at the end of a batch run. */
public final class ReportFormatter {
    private ReportFormatter() {}

    public static String format(ProcessingReport r) {
        StringBuilder sb = new StringBuilder();
        sb.append("-- Records (in arrival order) --\n");
        sb.append(String.format("  %-4s %-12s %-10s %-4s %-8s %-9s %-14s %-3s %s%n",
                "#", "requestId", "txnId", "seq", "type", "account", "status", "att", "detail"));
        for (RecordRow x : r.records()) {
            sb.append(String.format("  %-4d %-12s %-10s %-4s %-8s %-9s %-14s %-3d %s%n",
                    x.receipt(), x.requestId(), x.transactionId(), x.sequence(), x.type(), x.account(),
                    x.status(), x.attempts(), x.detail()));
        }
        sb.append("\n-- Counts by status --\n");
        r.countsByStatus().forEach((k, v) -> sb.append(String.format("  %-14s %d%n", k, v)));
        sb.append("\n-- Failure reasons --\n");
        if (r.failureReasons().isEmpty()) sb.append("  none\n");
        r.failureReasons().forEach((k, v) -> sb.append(String.format("  %-28s %d%n", k, v)));
        sb.append("\n-- Sequence gaps --\n");
        if (r.gaps().isEmpty()) sb.append("  none\n");
        r.gaps().forEach(g -> sb.append(String.format("  scope=%s missing %d..%d, %d record(s) waiting%n",
                g.scope(), g.missingFrom(), g.missingTo(), g.waiting())));
        sb.append("\n-- Reconciliation (state store vs ledger) --\n");
        if (r.reconciliation().consistent()) {
            sb.append("  OK: every PROCESSED transaction has exactly one ledger entry, and vice versa\n");
        } else {
            r.reconciliation().issues().forEach(i -> sb.append("  MISMATCH ").append(i).append('\n'));
        }
        sb.append("\n-- Balances (masked accounts) --\n");
        r.balances().forEach((k, v) -> sb.append(String.format("  %-9s %s%n", k, v)));
        return sb.toString();
    }
}
