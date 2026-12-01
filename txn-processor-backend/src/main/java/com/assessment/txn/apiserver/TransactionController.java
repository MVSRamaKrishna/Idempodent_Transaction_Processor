package com.assessment.txn.apiserver;

import com.assessment.txn.apiserver.dto.ErrorResponse;
import com.assessment.txn.apiserver.dto.TransactionView;
import com.assessment.txn.domain.Identifiers;
import com.assessment.txn.domain.TransactionPayload;
import com.assessment.txn.domain.TransactionRecord;
import com.assessment.txn.exception.ApiException;
import com.assessment.txn.processing.IntakeService.IntakeResult;
import com.assessment.txn.processing.TransactionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
public class TransactionController {

    private final TransactionService service;

    public TransactionController(TransactionService service) { this.service = service; }

    /**
     * 202 accepted · 200 duplicate · 409 idempotency/sequence conflict · 422 validation errors.
     * The Idempotency-Key header supplies the requestId (a "requestId" body field is the fallback).
     */
    @PostMapping(value = "/transactions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> submit(@RequestHeader(value = "Idempotency-Key", required = false) String key,
                                    @RequestBody TransactionPayload payload) {
        String requestId = key != null ? key.trim() : (payload.requestId() == null ? null : payload.requestId().trim());
        if (!Identifiers.isSafeKey(requestId)) {
            throw ApiException.badRequest("Idempotency-Key header is required (1-128 letters, digits, . _ : -)");
        }

        IntakeResult r = service.submit(requestId, payload);
        TransactionRecord rec = r.record();
        TransactionView view = ViewMapper.toView(rec);

        return switch (r.outcome()) {
            case ACCEPTED -> ResponseEntity.status(HttpStatus.ACCEPTED).location(statusUri(rec.getId())).body(view);
            case DUPLICATE_REQUEST -> ResponseEntity.ok().location(statusUri(rec.getId())).body(view);
            case DUPLICATE_BUSINESS -> ResponseEntity.ok().location(statusUri(rec.getDuplicateOf())).body(view);
            case IDEMPOTENCY_CONFLICT, SEQUENCE_CONFLICT -> ResponseEntity.status(HttpStatus.CONFLICT).body(view);
            case REJECTED_VALIDATION -> ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(new ErrorResponse("VALIDATION_FAILED", "request failed validation", r.errors(), rec.getId()));
        };
    }

    @GetMapping("/transactions/{receipt}")
    public TransactionView status(@PathVariable long receipt) {
        return service.find(receipt).map(ViewMapper::toView)
                .orElseThrow(() -> ApiException.notFound("transaction not found"));
    }

    private static URI statusUri(long receipt) { return URI.create("/transactions/" + receipt); }
}
