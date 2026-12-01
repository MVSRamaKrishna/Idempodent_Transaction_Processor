package com.assessment.txn.apiserver.dto;

import java.time.Instant;

public record HistoryItem(String status, Instant at, String note) {}
