package com.assessment.txn.ledger;

import com.assessment.txn.domain.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;

public record LedgerEntry(String transactionId, String accountId, TransactionType type, BigDecimal signedAmount,
                          String currency, BigDecimal balanceAfter, Instant postedAt, String reversalOf) {}
