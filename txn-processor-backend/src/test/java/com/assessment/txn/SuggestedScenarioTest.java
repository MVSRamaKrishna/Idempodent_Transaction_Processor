package com.assessment.txn;

import com.assessment.txn.domain.TransactionStatus;
import com.assessment.txn.ledger.LedgerGateway;
import com.assessment.txn.observability.ProcessingReport;
import com.assessment.txn.processing.IntakeService.Outcome;
import com.assessment.txn.processing.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.Duration;

import static com.assessment.txn.TestSupport.tx;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"txn.retry.base-delay-ms=5", "txn.retry.max-delay-ms=20", "txn.admin-token=test-token-0123456789"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SuggestedScenarioTest {

    @Autowired TransactionService service;
    @Autowired LedgerGateway ledger;

    @Test
    void suggestedScenarioEndToEnd() {
        service.setFaults("TXN-2005:FAIL_AFTER_APPLY");     // lost ack on the last transaction

        service.submit("REQ-2", tx("TXN-2002", 2, "ACC-201", "DEBIT", "40"));
        service.submit("REQ-1", tx("TXN-2001", 1, "ACC-201", "CREDIT", "100"));
        var dup = service.submit("REQ-2-DUP", tx("TXN-2002", 2, "ACC-201", "DEBIT", "40"));
        service.submit("REQ-3", tx("TXN-2003", 3, "ACC-201", "CREDIT", "25"));
        var bad = service.submit("REQ-4", tx("TXN-2004", 4, "ACC-202", "CREDIT", "0"));
        service.submit("REQ-5", tx("TXN-2005", 5, "ACC-203", "CREDIT", "500"));

        assertEquals(Outcome.DUPLICATE_BUSINESS, dup.outcome());
        assertEquals(Outcome.REJECTED_VALIDATION, bad.outcome());
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));

        ProcessingReport r = service.report();
        assertEquals(4, r.countsByStatus().get(TransactionStatus.PROCESSED.name()));
        assertEquals(1, r.countsByStatus().get(TransactionStatus.DUPLICATE.name()));
        assertEquals(1, r.countsByStatus().get(TransactionStatus.FAILED.name()));
        assertTrue(r.reconciliation().consistent(), r.reconciliation().issues().toString());
        assertEquals(0, new BigDecimal("85.00").compareTo(ledger.balances().get("ACC-201")));
        assertEquals(0, new BigDecimal("500.00").compareTo(ledger.balances().get("ACC-203")));
        // the lost ack was retried: attempt 2 hit the idempotent ledger, still exactly one entry
        assertEquals(2, service.find(6).orElseThrow().getAttempts());
        assertEquals(4, ledger.entries().size());
    }
}
