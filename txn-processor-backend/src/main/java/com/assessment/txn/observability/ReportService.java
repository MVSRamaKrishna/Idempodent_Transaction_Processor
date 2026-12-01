package com.assessment.txn.observability;

import com.assessment.txn.domain.Identifiers;
import com.assessment.txn.domain.ReasonCode;
import com.assessment.txn.domain.TransactionRecord;
import com.assessment.txn.domain.TransactionStatus;
import com.assessment.txn.ledger.LedgerEntry;
import com.assessment.txn.ledger.LedgerGateway;
import com.assessment.txn.observability.ProcessingReport.Reconciliation;
import com.assessment.txn.observability.ProcessingReport.RecordRow;
import com.assessment.txn.ordering.Sequencer;
import com.assessment.txn.store.TransactionStateStore;
import org.springframework.stereotype.Service;

import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

@Service
public class ReportService {
    private final TransactionStateStore store;
    private final LedgerGateway ledger;
    private final Sequencer sequencer;
    private final Metrics metrics;

    public ReportService(TransactionStateStore store, LedgerGateway ledger, Sequencer sequencer, Metrics metrics) {
        this.store = store;
        this.ledger = ledger;
        this.sequencer = sequencer;
        this.metrics = metrics;
    }

    public ProcessingReport build() {
        List<TransactionRecord> all = store.findAll();

        Map<String, Long> counts = new LinkedHashMap<>();
        for (TransactionStatus s : TransactionStatus.values()) counts.put(s.name(), 0L);
        Map<String, Long> failures = new TreeMap<>();
        List<RecordRow> rows = new ArrayList<>();

        for (TransactionRecord r : all) {
            counts.merge(r.getStatus().name(), 1L, Long::sum);
            ReasonCode reason = r.getReason();
            if (r.getStatus() == TransactionStatus.FAILED && reason != null) failures.merge(reason.name(), 1L, Long::sum);
            rows.add(toRow(r));
        }

        Map<String, String> balances = new TreeMap<>();
        ledger.balances().forEach((acc, bal) ->
                balances.put(Masking.account(acc), bal.setScale(2, RoundingMode.HALF_UP).toPlainString()));

        return new ProcessingReport(Instant.now(), all.size(), counts, failures, sequencer.gaps(),
                reconcile(all), balances, metrics.snapshot(), rows);
    }

    /** State store vs ledger: every PROCESSED transaction has exactly one ledger entry, and vice versa. */
    private Reconciliation reconcile(List<TransactionRecord> all) {
        Set<String> processed = new HashSet<>();
        for (TransactionRecord r : all) {
            if (r.getStatus() == TransactionStatus.PROCESSED && r.getTransaction() != null) {
                processed.add(r.getTransaction().transactionId());
            }
        }
        Set<String> posted = new HashSet<>();
        for (LedgerEntry e : ledger.entries()) posted.add(e.transactionId());

        List<String> issues = new ArrayList<>();
        for (String id : new TreeSet<>(processed)) {
            if (!posted.contains(id)) issues.add("PROCESSED_WITHOUT_LEDGER_ENTRY: " + id);
        }
        for (String id : new TreeSet<>(posted)) {
            if (!processed.contains(id)) issues.add("LEDGER_ENTRY_WITHOUT_PROCESSED_STATE: " + id);
        }
        return new Reconciliation(issues.isEmpty(), issues);
    }


    private static RecordRow toRow(TransactionRecord r) {
        String detail = "";
        if (r.getDuplicateOf() != null) detail = "duplicate of #" + r.getDuplicateOf();
        else if (r.getReason() != null) detail = r.getReason() + (r.getErrorMessage() == null ? "" : ": " + r.getErrorMessage());
        String reqId = Identifiers.isSafeKey(r.getRequestId()) ? r.getRequestId() : "-";
        Long seq = r.getSequence();
        return new RecordRow(r.getId(), reqId, r.transactionIdOrDash(), seq == null ? "-" : seq.toString(),
                r.typeOrDash(), Masking.account(r.accountOrNull()), r.getStatus().name(), r.getAttempts(), detail);
    }

}
