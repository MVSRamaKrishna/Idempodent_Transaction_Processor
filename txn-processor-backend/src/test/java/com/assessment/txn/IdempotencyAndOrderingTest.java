package com.assessment.txn;

import com.assessment.txn.domain.ReasonCode;
import com.assessment.txn.domain.TransactionStatus;
import com.assessment.txn.ledger.LedgerGateway;
import com.assessment.txn.processing.IntakeService.Outcome;
import com.assessment.txn.processing.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.assessment.txn.TestSupport.tx;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"txn.retry.base-delay-ms=5", "txn.retry.max-delay-ms=20", "txn.admin-token=test-token-0123456789"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class IdempotencyAndOrderingTest {

    @Autowired TransactionService service;
    @Autowired LedgerGateway ledger;

    @Test
    void sameRequestIdReturnsOriginal() {
        var first = service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "10"));
        var again = service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "10"));
        assertEquals(Outcome.ACCEPTED, first.outcome());
        assertEquals(Outcome.DUPLICATE_REQUEST, again.outcome());
        assertSame(first.record(), again.record());
    }

    @Test
    void samePayloadDifferentKeyIsDuplicate_differentPayloadIsConflict() {
        service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "10"));
        var dup = service.submit("K-2", tx("TXN-1", 1, "ACC-1", "CREDIT", "10"));
        var conflict = service.submit("K-3", tx("TXN-1", 1, "ACC-1", "CREDIT", "11"));
        assertEquals(Outcome.DUPLICATE_BUSINESS, dup.outcome());
        assertEquals(Outcome.IDEMPOTENCY_CONFLICT, conflict.outcome());
        assertEquals(ReasonCode.IDEMPOTENCY_CONFLICT, conflict.record().getReason());
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));
        assertEquals(1, ledger.entries().size());
    }

    @Test
    void rejectedRequestDoesNotBurnItsKey() {
        var bad = service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "-5"));
        var good = service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "5"));
        assertEquals(Outcome.REJECTED_VALIDATION, bad.outcome());
        assertEquals(Outcome.ACCEPTED, good.outcome());
    }

    @Test
    void sixtyFourConcurrentCopiesHaveOneWinner() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Future<Outcome>> futures = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            final String key = "K-" + i;                       // distinct keys, same business payload
            Callable<Outcome> c = () -> service.submit(key, tx("TXN-9", 1, "ACC-9", "CREDIT", "100")).outcome();
            futures.add(pool.submit(c));
        }
        int accepted = 0;
        for (Future<Outcome> f : futures) if (f.get() == Outcome.ACCEPTED) accepted++;
        pool.shutdown();
        assertEquals(1, accepted);
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));
        assertEquals(0, new BigDecimal("100.00").compareTo(ledger.balances().get("ACC-9")));
    }

    @Test
    void debitBeforeItsFundingCreditWaitsThenProcessesInOrder() {
        var debit = service.submit("K-2", tx("TXN-2", 2, "ACC-1", "DEBIT", "40"));
        assertEquals(TransactionStatus.PENDING, debit.record().getStatus());     // parked: seq 1 not seen
        assertEquals(1, service.report().gaps().size());

        service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "100"));
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));

        assertEquals(TransactionStatus.PROCESSED, debit.record().getStatus());
        assertEquals(0, new BigDecimal("60.00").compareTo(ledger.balances().get("ACC-1")));
        assertTrue(service.report().gaps().isEmpty());
    }

    @Test
    void invalidRecordReleasesItsSlot() {
        service.submit("K-1", tx("TXN-1", 1, "ACC-1", "CREDIT", "10"));
        service.submit("K-2", tx("TXN-2", 2, "ACC-1", "CREDIT", "0"));            // invalid, seq 2 released
        var third = service.submit("K-3", tx("TXN-3", 3, "ACC-1", "CREDIT", "10"));
        assertTrue(service.awaitIdle(Duration.ofSeconds(10)));
        assertEquals(TransactionStatus.PROCESSED, third.record().getStatus());
    }

    @Test
    void sequenceConflictIsRejected() {
        service.submit("K-2", tx("TXN-2", 2, "ACC-1", "CREDIT", "10"));
        var clash = service.submit("K-X", tx("TXN-X", 2, "ACC-1", "CREDIT", "10"));
        assertEquals(Outcome.SEQUENCE_CONFLICT, clash.outcome());
    }
}
