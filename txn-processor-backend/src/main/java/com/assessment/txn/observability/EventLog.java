package com.assessment.txn.observability;

import com.assessment.txn.config.TxnProperties;
import com.assessment.txn.domain.TransactionRecord;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JSON-lines structured event log. Goes to stderr (and optionally a file); masked accounts and
 * no amounts, so it is safe to ship to a log aggregator.
 */
@Component
public class EventLog {
    private final ObjectMapper mapper = new ObjectMapper();
    private final PrintStream out = System.err;
    private final boolean quiet;
    private BufferedWriter file;

    public EventLog(TxnProperties props) {
        this.quiet = props.quiet();
        if (props.eventLogFile() != null && !props.eventLogFile().isBlank()) {
            try {
                Path p = Path.of(props.eventLogFile());
                if (p.getParent() != null) Files.createDirectories(p.getParent());
                file = Files.newBufferedWriter(p, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new IllegalStateException("cannot open event log file", e);
            }
        }
    }

    public void log(String event, TransactionRecord r, String detail) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ts", Instant.now().toString());
        m.put("event", event);
        if (r != null) {
            m.put("receipt", r.getId());
            m.put("requestId", r.getRequestId());
            m.put("transactionId", r.transactionIdOrDash());
            m.put("account", Masking.account(r.accountOrNull()));
            m.put("status", r.getStatus().name());
            m.put("attempt", r.getAttempts());
            if (r.getReason() != null) m.put("reason", r.getReason().name());
        }
        if (detail != null) m.put("detail", detail);
        write(m);
    }

    private synchronized void write(Map<String, Object> m) {
        try {
            String line = mapper.writeValueAsString(m);
            if (!quiet) out.println(line);
            if (file != null) { file.write(line); file.newLine(); file.flush(); }
        } catch (JsonProcessingException e) {
            // never fail processing because of logging
        } catch (IOException e) {
            // ditto
        }
    }

    @PreDestroy
    public synchronized void close() {
        if (file != null) {
            try { file.close(); } catch (IOException ignored) { }
        }
    }
}
