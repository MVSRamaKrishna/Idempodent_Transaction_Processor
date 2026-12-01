package com.assessment.txn.domain;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class RequestValidator {

    private static final Pattern CURRENCY = Pattern.compile("^[A-Z]{3}$");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000000");

    public ValidationResult validate(TransactionPayload p) {
        List<String> errors = new ArrayList<>();

        String txnId = null;
        if (isBlank(p.transactionId())) errors.add("transactionId: required");
        else if (!Identifiers.isSafeId(p.transactionId().trim())) errors.add("transactionId: must be 1-64 letters, digits, '-' or '_'");
        else txnId = p.transactionId().trim();

        Long seq = null;
        if (isBlank(p.sequenceNumber())) errors.add("sequenceNumber: required");
        else {
            try {
                long s = Long.parseLong(p.sequenceNumber().trim());
                if (s <= 0) errors.add("sequenceNumber: must be a positive whole number");
                else seq = s;
            } catch (NumberFormatException e) {
                errors.add("sequenceNumber: must be a positive whole number");
            }
        }

        String account = null;
        if (isBlank(p.accountId())) errors.add("accountId: required");
        else if (!Identifiers.isSafeId(p.accountId().trim())) errors.add("accountId: must be 1-64 letters, digits, '-' or '_'");
        else account = p.accountId().trim();

        TransactionType type = null;
        if (isBlank(p.transactionType())) errors.add("transactionType: required");
        else {
            try {
                type = TransactionType.valueOf(p.transactionType().trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                errors.add("transactionType: must be CREDIT, DEBIT or REVERSAL");
            }
        }

        BigDecimal amount = parseAmount(p.amount(), errors);

        String currency = null;
        if (isBlank(p.currency())) errors.add("currency: required");
        else if (!CURRENCY.matcher(p.currency().trim().toUpperCase(Locale.ROOT)).matches()) errors.add("currency: must be a 3-letter code");
        else currency = p.currency().trim().toUpperCase(Locale.ROOT);

        String reversalOf = null;
        if (type == TransactionType.REVERSAL) {
            if (isBlank(p.reversalOf())) errors.add("reversalOf: required for REVERSAL");
            else if (!Identifiers.isSafeId(p.reversalOf().trim())) errors.add("reversalOf: must be a valid transaction id");
            else reversalOf = p.reversalOf().trim();
        } else if (type != null && !isBlank(p.reversalOf())) {
            errors.add("reversalOf: only allowed for REVERSAL");
        }

        if (!errors.isEmpty()) return new ValidationResult(null, List.copyOf(errors), seq, account);
        return new ValidationResult(new ValidatedTransaction(txnId, seq, account, type, amount, currency, reversalOf),
                List.of(), seq, account);
    }

    private static BigDecimal parseAmount(String text, List<String> errors) {
        if (isBlank(text)) { errors.add("amount: required"); return null; }
        String t = text.trim();
        if (t.length() > 32) { errors.add("amount: must be a number"); return null; }
        BigDecimal v;
        try {
            v = new BigDecimal(t);
        } catch (NumberFormatException e) {
            errors.add("amount: must be a number");
            return null;
        }
        if (v.signum() <= 0) { errors.add("amount: must be greater than zero"); return null; }
        if (v.stripTrailingZeros().scale() > 2) { errors.add("amount: at most 2 decimal places"); return null; }
        if (v.compareTo(MAX_AMOUNT) > 0) { errors.add("amount: too large"); return null; }
        return v.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
}
