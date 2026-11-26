package com.securepay.lab.common;

import java.time.Instant;
import java.util.Map;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        String correlationId,
        String securityEventId,
        Map<String, String> fieldErrors
) {
    public static ApiErrorResponse of(int status, String error, String code, String message, String path, String correlationId) {
        return new ApiErrorResponse(Instant.now(), status, error, code, message, path, correlationId, null, null);
    }

    public static ApiErrorResponse withSecurityEvent(int status, String error, String code, String message, String path,
                                                     String correlationId, String securityEventId) {
        return new ApiErrorResponse(Instant.now(), status, error, code, message, path, correlationId, securityEventId, null);
    }
}
