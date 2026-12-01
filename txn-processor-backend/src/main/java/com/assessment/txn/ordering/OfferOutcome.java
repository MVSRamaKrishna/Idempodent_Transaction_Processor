package com.assessment.txn.ordering;

import com.assessment.txn.domain.TransactionRecord;

import java.util.List;

public record OfferOutcome(boolean conflict, String conflictMessage, List<TransactionRecord> ready) {
    public static OfferOutcome conflict(String message) { return new OfferOutcome(true, message, List.of()); }
    public static OfferOutcome ready(List<TransactionRecord> ready) { return new OfferOutcome(false, null, ready); }
}
