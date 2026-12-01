package com.assessment.txn.apiserver;

import com.assessment.txn.observability.ProcessingReport;
import com.assessment.txn.processing.TransactionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class ReportController {
    private final TransactionService service;

    public ReportController(TransactionService service) { this.service = service; }

    @GetMapping("/report")
    public ProcessingReport report() { return service.report(); }

    @GetMapping("/health")
    public Map<String, String> health() { return Map.of("status", "UP"); }
}
