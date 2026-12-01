package com.assessment.txn.apiserver.dto;

import java.time.Instant;
import java.util.List;

/** Public representation of a request. Accounts are masked; amounts are never exposed. */
public record TransactionView(
        long receipt,
        String requestId,
        String transactionId,
        Long sequenceNumber,
        String type,
        String account,
        String status,
        int attempts,
        String errorCode,
        String errorMessage,
        Long duplicateOf,
        Instant createdAt,
        Instant updatedAt,
        List<HistoryItem> history) {}
