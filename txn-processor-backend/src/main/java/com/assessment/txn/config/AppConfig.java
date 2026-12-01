package com.assessment.txn.config;

import com.assessment.txn.ledger.FaultInjector;
import com.assessment.txn.ledger.FaultyLedgerGateway;
import com.assessment.txn.ledger.InMemoryLedger;
import com.assessment.txn.ledger.LedgerGateway;
import com.assessment.txn.ordering.Sequencer;
import com.assessment.txn.processing.RetryPolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.SecureRandom;
import java.util.Base64;

@Configuration
@EnableConfigurationProperties(TxnProperties.class)
public class AppConfig {

    @Bean
    public FaultInjector faultInjector(TxnProperties p) {
        FaultInjector injector = new FaultInjector();
        if (p.faults() != null && !p.faults().isBlank()) injector.configure(p.faults());
        return injector;
    }

    @Bean
    public LedgerGateway ledgerGateway(FaultInjector injector) {
        return new FaultyLedgerGateway(new InMemoryLedger(), injector);
    }

    @Bean
    public Sequencer sequencer(TxnProperties p) { return new Sequencer(p.orderingScope()); }

    @Bean
    public RetryPolicy retryPolicy(TxnProperties p) {
        return new RetryPolicy(p.retry().maxAttempts(), p.retry().baseDelayMs(), p.retry().maxDelayMs());
    }

    @Bean
    public AdminToken adminToken(TxnProperties p) {
        String token = p.adminToken();
        if (token == null || token.isBlank()) {
            byte[] raw = new byte[24];
            new SecureRandom().nextBytes(raw);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            System.err.println("txn: no txn.admin-token configured; one-off admin token: " + token);
        } else if (token.length() < 16) {
            throw new IllegalStateException("txn.admin-token must be at least 16 characters");
        }
        return new AdminToken(token);
    }
}
