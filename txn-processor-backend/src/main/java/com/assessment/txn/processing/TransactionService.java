package com.assessment.txn.processing;

import com.assessment.txn.domain.TransactionPayload;
import com.assessment.txn.domain.TransactionRecord;
import com.assessment.txn.ingestion.IncomingRequest;
import com.assessment.txn.ingestion.TransactionSource;
import com.assessment.txn.ledger.FaultInjector;
import com.assessment.txn.observability.EventLog;
import com.assessment.txn.observability.ProcessingReport;
import com.assessment.txn.observability.ReportService;
import com.assessment.txn.processing.IntakeService.IntakeResult;
import com.assessment.txn.store.TransactionStateStore;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** Facade used by the REST controllers and the batch runner. */
@Service
public class TransactionService {
    private final IntakeService intake;
    private final TransactionStateStore store;
    private final WorkQueue queue;
    private final ReportService reports;
    private final FaultInjector faults;
    private final EventLog events;

    public TransactionService(IntakeService intake, TransactionStateStore store, WorkQueue queue,
                              ReportService reports, FaultInjector faults, EventLog events) {
        this.intake = intake;
        this.store = store;
        this.queue = queue;
        this.reports = reports;
        this.faults = faults;
        this.events = events;
    }

    public IntakeResult submit(String requestId, TransactionPayload payload) { return intake.submit(requestId, payload); }

    public Optional<TransactionRecord> find(long receipt) { return store.findById(receipt); }

    public ProcessingReport report() { return reports.build(); }

    /** Reads every request from a source and submits it. Returns how many were submitted. */
    public int ingest(TransactionSource source) throws IOException {
        List<IncomingRequest> items = source.readAll();
        int n = 0;
        for (IncomingRequest in : items) {
            n++;
            String key = com.assessment.txn.domain.Identifiers.isSafeKey(in.requestId()) ? in.requestId() : "AUTO-" + n;
            intake.submit(key, in.payload());
        }
        return n;
    }

    /** Operator replay of retryable FAILED records (fresh attempt budget). Returns how many were re-queued. */
    public int replayFailed() {
        int n = 0;
        for (TransactionRecord r : store.findAll()) {
            if (r.prepareReplay()) {
                events.log("REPLAY", r, null);
                queue.submit(r.getId());
                n++;
            }
        }
        return n;
    }

    public boolean awaitIdle(Duration timeout) { return queue.awaitIdle(timeout); }

    public void setFaults(String spec) { faults.configure(spec); }

    public void clearFaults() { faults.clear(); }
}
