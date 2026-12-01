package com.assessment.txn.ordering;

/** A missing run of sequence numbers with later records parked behind it. */
public record GapInfo(String scope, long missingFrom, long missingTo, int waiting) {}
