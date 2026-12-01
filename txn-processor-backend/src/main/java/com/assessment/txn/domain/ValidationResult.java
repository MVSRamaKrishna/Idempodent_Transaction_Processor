package com.assessment.txn.domain;

import java.util.List;

/**
 * @param transaction  non-null when valid
 * @param errors       safe messages ("field: rule"), never containing input values
 * @param sequenceHint parsed sequence even when other fields failed (so its slot can be released)
 * @param accountHint  valid account id even when other fields failed (needed for per-account scope)
 */
public record ValidationResult(ValidatedTransaction transaction, List<String> errors, Long sequenceHint, String accountHint) {
    public boolean valid() { return transaction != null && errors.isEmpty(); }
}
