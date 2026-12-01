package com.assessment.txn.processing;

import com.assessment.txn.config.TxnProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Worker threads draining the {@link WorkQueue}. */
@Component
public class BackgroundWorker {
    private static final Logger log = LoggerFactory.getLogger(BackgroundWorker.class);

    private final WorkQueue queue;
    private final TransactionProcessor processor;
    private final int workers;
    private volatile boolean running;
    private ExecutorService pool;

    public BackgroundWorker(WorkQueue queue, TransactionProcessor processor, TxnProperties props) {
        this.queue = queue;
        this.processor = processor;
        this.workers = Math.max(1, props.workers());
    }

    @PostConstruct
    public void start() {
        running = true;
        AtomicInteger n = new AtomicInteger();
        pool = Executors.newFixedThreadPool(workers, r -> {
            Thread t = new Thread(r, "txn-worker-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        for (int i = 0; i < workers; i++) pool.submit(this::loop);
    }

    private void loop() {
        while (running) {
            try {
                Long id = queue.poll(200);
                if (id == null) continue;
                try {
                    processor.process(id);
                } catch (Throwable t) {                       // a worker must never die
                    log.error("worker error: {}", t.getClass().getSimpleName());
                } finally {
                    queue.done();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    @PreDestroy
    public void stop() {
        running = false;
        if (pool != null) pool.shutdownNow();
    }
}
