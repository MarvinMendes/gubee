package com.gubee.stock.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        OffsetDateTime timestamp,
        int status,
        String error,
        String message,
        List<FieldViolation> violations
) {

    public record FieldViolation(String field, String message) {
    }

    public static ErrorResponse of(int status, String error, String message) {
        return new ErrorResponse(OffsetDateTime.now(), status, error, message, null);
    }

    public static ErrorResponse withViolations(int status, String error, String message, List<FieldViolation> violations) {
        return new ErrorResponse(OffsetDateTime.now(), status, error, message, violations);
    }
}
