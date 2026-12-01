package com.assessment.txn.store;

import com.assessment.txn.domain.TransactionPayload;
import com.assessment.txn.domain.TransactionRecord;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class InMemoryTransactionStateStore implements TransactionStateStore {

    private final AtomicLong ids = new AtomicLong();
    private final ConcurrentSkipListMap<Long, TransactionRecord> records = new ConcurrentSkipListMap<>();
    private final ConcurrentHashMap<String, Long> requestKeys = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, BusinessClaim> businessKeys = new ConcurrentHashMap<>();

    @Override
    public TransactionRecord create(String requestId, TransactionPayload payload) {
        TransactionRecord r = new TransactionRecord(ids.incrementAndGet(), requestId, payload);
        records.put(r.getId(), r);
        return r;
    }

    @Override public Optional<TransactionRecord> findById(long id) { return Optional.ofNullable(records.get(id)); }

    @Override
    public Optional<TransactionRecord> findByRequestId(String requestId) {
        Long id = requestKeys.get(requestId);
        return id == null ? Optional.empty() : findById(id);
    }

    @Override public List<TransactionRecord> findAll() { return new ArrayList<>(records.values()); }

    @Override public boolean claimRequestId(String requestId, long recordId) {
        return requestKeys.putIfAbsent(requestId, recordId) == null;
    }

    @Override
    public Optional<BusinessClaim> claimBusinessKey(String transactionId, String fingerprint, long recordId) {
        BusinessClaim mine = new BusinessClaim(fingerprint, recordId);
        BusinessClaim existing = businessKeys.putIfAbsent(transactionId, mine);
        return Optional.ofNullable(existing);
    }
}
