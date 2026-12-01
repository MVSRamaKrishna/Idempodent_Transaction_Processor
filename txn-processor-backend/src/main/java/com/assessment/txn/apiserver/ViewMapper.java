package com.assessment.txn.apiserver;

import com.assessment.txn.apiserver.dto.HistoryItem;
import com.assessment.txn.apiserver.dto.TransactionView;
import com.assessment.txn.domain.Identifiers;
import com.assessment.txn.domain.TransactionRecord;
import com.assessment.txn.observability.Masking;

public final class ViewMapper {
    private ViewMapper() {}

    public static TransactionView toView(TransactionRecord r) {
        return new TransactionView(
                r.getId(),
                Identifiers.isSafeKey(r.getRequestId()) ? r.getRequestId() : null,
                "-".equals(r.transactionIdOrDash()) ? null : r.transactionIdOrDash(),
                r.getSequence(),
                r.getTransaction() == null ? null : r.getTransaction().type().name(),
                Masking.account(r.accountOrNull()),
                r.getStatus().name(),
                r.getAttempts(),
                r.getReason() == null ? null : r.getReason().name(),
                r.getErrorMessage(),
                r.getDuplicateOf(),
                r.getCreatedAt(),
                r.getUpdatedAt(),
                r.getHistory().stream().map(h -> new HistoryItem(h.status().name(), h.at(), h.note())).toList());
    }
}
