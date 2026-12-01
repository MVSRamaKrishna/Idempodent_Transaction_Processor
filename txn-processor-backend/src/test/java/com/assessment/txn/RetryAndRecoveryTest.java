package com.assessment.txn;

import com.assessment.txn.domain.ReasonCode;
import com.assessment.txn.domain.TransactionStatus;
import com.assessment.txn.ledger.LedgerGateway;
import com.assessment.txn.processing.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.Duration;

import static com.assessment.txn.TestSupport.tx;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"txn.retry.max-attempts=3", "txn.retry.base-delay-ms=5", "txn.retry.max-delay-ms=20",
        "txn.admin-token=test-token-0123456789"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class RetryAndRecoveryTest {

    @Autowired TransactionService service;
    @Autowired LedgerGateway ledger;

    @Test
    void failBeforeApplyIsRetriedAndSucceeds() {
        service.setFaults("TXN-1:FAIL_BEFORE_APPLY*2");
        var r = service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "10"));
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));
        assertEquals(TransactionStatus.PROCESSED, r.record().getStatus());
        assertEquals(3, r.record().getAttempts());
    }

    @Test
    void exhaustionFailsWithoutBlockingLaterSequences_thenReplayRecoversWithoutDoublePosting() {
        service.setFaults("TXN-1:FAIL_AFTER_APPLY*10");
        var first = service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "50"));
        var second = service.submit("K-2", tx("TXN-2", 2, "ACC-2", "CREDIT", "20"));
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));

        assertEquals(TransactionStatus.FAILED, first.record().getStatus());
        assertEquals(ReasonCode.RETRY_EXHAUSTED, first.record().getReason());
        assertEquals(TransactionStatus.PROCESSED, second.record().getStatus());       // not blocked
        // reconciliation flags the lost ack: ledger has the entry, state says FAILED
        assertFalse(service.report().reconciliation().consistent());

        service.clearFaults();
        assertEquals(1, service.replayFailed());
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));

        assertEquals(TransactionStatus.PROCESSED, first.record().getStatus());
        assertEquals(2, ledger.entries().size());                                     // no double posting
        assertEquals(0, new BigDecimal("50.00").compareTo(ledger.balances().get("ACC-1")));
        assertTrue(service.report().reconciliation().consistent());
    }

    @Test
    void businessFailuresAreIsolated() {
        service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "10"));
        var overdraw = service.submit("K-2", tx("TXN-2", 2, "ACC-1", "DEBIT", "999"));
        var after = service.submit("K-3", tx("TXN-3", 3, "ACC-1", "CREDIT", "5"));
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));
        assertEquals(ReasonCode.INSUFFICIENT_FUNDS, overdraw.record().getReason());
        assertEquals(TransactionStatus.PROCESSED, after.record().getStatus());
    }
}
