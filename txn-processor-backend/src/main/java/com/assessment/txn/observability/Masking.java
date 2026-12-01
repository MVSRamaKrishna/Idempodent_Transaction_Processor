package com.assessment.txn.observability;

public final class Masking {
    private Masking() {}

    /** ACC-201 -> ****201. Raw account ids never reach logs, reports or API responses. */
    public static String account(String accountId) {
        if (accountId == null || accountId.isEmpty()) return "-";
        if (accountId.length() <= 3) return "****";
        return "****" + accountId.substring(accountId.length() - 3);
    }
}
