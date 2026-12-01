package com.assessment.txn.processing;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Delay queue of record ids (retries are scheduled with a delay) plus an "outstanding work" counter. */
@Component
public class WorkQueue {

    private record Item(long recordId, long readyAtNanos) implements Delayed {
        @Override public long getDelay(TimeUnit unit) { return unit.convert(readyAtNanos - System.nanoTime(), TimeUnit.NANOSECONDS); }
        @Override public int compareTo(Delayed o) { return Long.compare(readyAtNanos, ((Item) o).readyAtNanos); }
    }

    private final DelayQueue<Item> queue = new DelayQueue<>();
    private final AtomicInteger outstanding = new AtomicInteger();

    public void submit(long recordId) { submit(recordId, Duration.ZERO); }

    public void submit(long recordId, Duration delay) {
        outstanding.incrementAndGet();            // counted before it becomes visible, so idle detection is safe
        queue.put(new Item(recordId, System.nanoTime() + delay.toNanos()));
    }

    /** Next ready record id, or null on timeout. */
    public Long poll(long timeoutMs) throws InterruptedException {
        Item i = queue.poll(timeoutMs, TimeUnit.MILLISECONDS);
        return i == null ? null : i.recordId();
    }

    /** Call exactly once after each polled item is fully handled (follow-up work is submitted first). */
    public void done() { outstanding.decrementAndGet(); }

    public int outstanding() { return outstanding.get(); }

    public boolean awaitIdle(Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (outstanding.get() == 0) return true;
            try { Thread.sleep(10); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
        }
        return outstanding.get() == 0;
    }
}
