package com.assessment.txn.domain;

import java.util.regex.Pattern;

/** Safe identifier rules, shared by validation, logging and reporting so raw input is never echoed. */
public final class Identifiers {
    public static final Pattern SAFE_ID = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    public static final Pattern SAFE_KEY = Pattern.compile("^[A-Za-z0-9_.:-]{1,128}$");
    private Identifiers() {}

    public static boolean isSafeId(String s) { return s != null && SAFE_ID.matcher(s).matches(); }
    public static boolean isSafeKey(String s) { return s != null && SAFE_KEY.matcher(s).matches(); }
}
