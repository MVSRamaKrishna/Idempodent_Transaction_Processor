
package com.assessment.txn.apiserver;

import com.assessment.txn.apiserver.dto.ErrorResponse;
import com.assessment.txn.exception.ApiException;
import com.assessment.txn.exception.PayloadTooLargeException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Uniform JSON error responses.
 * Never echoes request input or exposes stack traces.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Handles application-specific API exceptions.
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> api(ApiException e) {

        return ResponseEntity
                .status(e.getStatus())
                .body(ErrorResponse.of(e.getCode(), e.getMessage()));
    }

    /**
     * Handles malformed JSON, missing request bodies,
     * and oversized payloads.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> unreadable(
            HttpMessageNotReadableException e) {

        for (Throwable t = e; t != null; t = t.getCause()) {

            if (t instanceof PayloadTooLargeException) {

                return ResponseEntity
                        .status(HttpStatus.PAYLOAD_TOO_LARGE)
                        .body(ErrorResponse.of(
                                "PAYLOAD_TOO_LARGE",
                                "request body too large"));
            }
        }

        return ResponseEntity
                .badRequest()
                .body(ErrorResponse.of(
                        "MALFORMED_BODY",
                        "request body is missing or is not valid JSON"));
    }

    /**
     * Handles unsupported content types.
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> mediaType() {

        return ResponseEntity
                .status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ErrorResponse.of(
                        "UNSUPPORTED_MEDIA_TYPE",
                        "only application/json is accepted"));
    }

    /**
     * Handles unsupported HTTP methods.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> method() {

        return ResponseEntity
                .status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ErrorResponse.of(
                        "METHOD_NOT_ALLOWED",
                        "method not allowed"));
    }

    /**
     * Handles missing resources and invalid path parameters.
     */
    @ExceptionHandler({
            NoResourceFoundException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ErrorResponse> notFound() {

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(
                        "NOT_FOUND",
                        "not found"));
    }

    /**
     * Handles all unexpected exceptions.
     * Logs exception class only; does not expose stack traces.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception e) {

        log.error(
                "unhandled error: {}",
                e.getClass().getSimpleName());

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(
                        "INTERNAL_ERROR",
                        "unexpected internal error"));
    }
}
