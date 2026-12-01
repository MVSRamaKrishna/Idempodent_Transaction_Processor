package com.assessment.txn.apiserver;

import com.assessment.txn.apiserver.dto.FaultRequest;
import com.assessment.txn.exception.ApiException;
import com.assessment.txn.processing.TransactionService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Operator endpoints; protected by {@link AdminAuthInterceptor}. */
@RestController
public class AdminController {
    private final TransactionService service;

    public AdminController(TransactionService service) { this.service = service; }

    @PostMapping("/admin/replay-failed")
    public Map<String, Integer> replay() { return Map.of("replayed", service.replayFailed()); }

    @PostMapping("/admin/faults")
    public Map<String, String> setFaults(@RequestBody FaultRequest req) {
        try {
            service.setFaults(req.spec());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest(e.getMessage());     // messages are fixed strings, never input echoes
        }
        return Map.of("faults", "configured");
    }

    @DeleteMapping("/admin/faults")
    public Map<String, String> clearFaults() {
        service.clearFaults();
        return Map.of("faults", "cleared");
    }
}
