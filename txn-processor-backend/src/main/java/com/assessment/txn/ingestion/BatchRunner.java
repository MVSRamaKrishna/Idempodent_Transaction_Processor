package com.assessment.txn.ingestion;

import com.assessment.txn.config.TxnProperties;
import com.assessment.txn.observability.ProcessingReport;
import com.assessment.txn.observability.ReportFormatter;
import com.assessment.txn.processing.TransactionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Batch mode: runs only when txn.input is set. Ingests the file, drains the queue, optionally replays
 * retryable failures, prints the operational report to stdout and optionally writes it as JSON.
 * Event log goes to stderr, report to stdout.
 */
@Component
@ConditionalOnProperty(prefix = "txn", name = "input")
public class BatchRunner implements ApplicationRunner {

    private final TxnProperties props;
    private final TransactionService service;
    private final ObjectMapper mapper;
    private final ConfigurableApplicationContext context;

    public BatchRunner(TxnProperties props, TransactionService service, ObjectMapper mapper, ConfigurableApplicationContext context) {
        this.props = props;
        this.service = service;
        this.mapper = mapper;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Duration timeout = Duration.ofSeconds(props.drainTimeoutSeconds());

        int n = service.ingest(new JsonFileTransactionSource(Path.of(props.input()), mapper));
        service.awaitIdle(timeout);

        if (props.replayFailed()) {
            service.clearFaults();                       // the simulated outage clears, then operators replay
            int replayed = service.replayFailed();
            System.err.println("txn: replayed " + replayed + " failed record(s)");
            service.awaitIdle(timeout);
        }

        ProcessingReport report = service.report();
        System.out.println(ReportFormatter.format(report));
        System.out.println("(" + n + " request(s) ingested)");

        if (props.report() != null && !props.report().isBlank()) writeJson(Path.of(props.report()), report);

        if (props.exitAfterBatch()) {
            int code = SpringApplication.exit(context, () -> 0);
            System.exit(code);
        }
    }

    private void writeJson(Path path, ProcessingReport report) throws IOException {
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        try (OutputStream out = Files.newOutputStream(path)) {
            mapper.writerWithDefaultPrettyPrinter().writeValue(out, report);
        }
    }
}
