package com.assessment.txn.observability;

import com.assessment.txn.ordering.GapInfo;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ProcessingReport(
        Instant generatedAt,
        int totalRecords,
        Map<String, Long> countsByStatus,
        Map<String, Long> failureReasons,
        List<GapInfo> gaps,
        Reconciliation reconciliation,
        Map<String, String> balances,
        Map<String, Long> metrics,
        List<RecordRow> records) {

    public record Reconciliation(boolean consistent, List<String> issues) {}

    public record RecordRow(long receipt, String requestId, String transactionId, String sequence, String type,
                            String account, String status, int attempts, String detail) {}
}
