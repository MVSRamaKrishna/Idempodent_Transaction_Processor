package com.assessment.txn.domain;

import java.time.Instant;

public record HistoryEntry(TransactionStatus status, Instant at, String note) {}
