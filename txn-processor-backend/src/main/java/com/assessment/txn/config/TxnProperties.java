package com.assessment.txn.config;

import com.assessment.txn.ordering.OrderingScope;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Externalised configuration (application.properties, -Dtxn.x, --txn.x=, or env TXN_X). */
@ConfigurationProperties(prefix = "txn")
public record TxnProperties(
        @DefaultValue("4") int workers,
        @DefaultValue("GLOBAL") OrderingScope orderingScope,
        @DefaultValue Retry retry,
        @DefaultValue("65536") int maxBodyBytes,
        @DefaultValue("60") int drainTimeoutSeconds,
        String adminToken,
        String input,
        String report,
        String faults,
        @DefaultValue("false") boolean replayFailed,
        @DefaultValue("false") boolean exitAfterBatch,
        @DefaultValue("false") boolean quiet,
        String eventLogFile) {

    public record Retry(
            @DefaultValue("5") int maxAttempts,
            @DefaultValue("100") long baseDelayMs,
            @DefaultValue("2000") long maxDelayMs) {}
}
