package com.assessment.txn.apiserver.dto;

import java.util.List;

public record ErrorResponse(String code, String message, List<String> errors, Long receipt) {
    public static ErrorResponse of(String code, String message) { return new ErrorResponse(code, message, null, null); }
}
