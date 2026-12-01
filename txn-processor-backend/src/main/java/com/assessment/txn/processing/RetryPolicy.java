package com.assessment.txn.processing;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/** Exponential backoff with "equal jitter" and a maximum attempt count. */
public class RetryPolicy {
    private final int maxAttempts;
    private final long baseMs;
    private final long maxMs;

    public RetryPolicy(int maxAttempts, long baseMs, long maxMs) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.baseMs = Math.max(1, baseMs);
        this.maxMs = Math.max(this.baseMs, maxMs);
    }

    public int maxAttempts() { return maxAttempts; }

    public boolean canRetry(int attemptsSoFar) { return attemptsSoFar < maxAttempts; }

    /** Delay before the next attempt, given how many attempts were already made (>= 1). */
    public Duration delay(int attemptsSoFar) {
        int shift = Math.min(Math.max(attemptsSoFar - 1, 0), 20);
        long exp = Math.min(maxMs, baseMs << shift);
        long half = exp / 2;
        long jittered = half + ThreadLocalRandom.current().nextLong(half + 1);
        return Duration.ofMillis(jittered);
    }
}
