package com.securepay.lab.common;

import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private String corrId() {
        String id = MDC.get("correlationId");
        return id != null ? id : "N/A";
    }

    @ExceptionHandler(AppExceptions.ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(AppExceptions.ResourceNotFoundException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                ApiErrorResponse.of(404, "Not Found", "RESOURCE_NOT_FOUND", ex.getMessage(), req.getRequestURI(), corrId())
        );
    }

    @ExceptionHandler(AppExceptions.BadRequestException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(AppExceptions.BadRequestException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
                ApiErrorResponse.withSecurityEvent(400, "Bad Request", "BAD_REQUEST", ex.getMessage(), req.getRequestURI(), corrId(), ex.getSecurityEventId())
        );
    }

    @ExceptionHandler(AppExceptions.ForbiddenAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(AppExceptions.ForbiddenAccessException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                ApiErrorResponse.withSecurityEvent(403, "Forbidden", "ACCESS_DENIED", ex.getMessage(), req.getRequestURI(), corrId(), ex.getSecurityEventId())
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleSpringAccessDenied(AccessDeniedException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                ApiErrorResponse.of(403, "Forbidden", "INSUFFICIENT_PRIVILEGES", "You do not have permission to access this resource.", req.getRequestURI(), corrId())
        );
    }

    @ExceptionHandler(AppExceptions.UnauthorizedException.class)
    public ResponseEntity<ApiErrorResponse> handleUnauthorized(AppExceptions.UnauthorizedException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                ApiErrorResponse.withSecurityEvent(401, "Unauthorized", "UNAUTHORIZED", ex.getMessage(), req.getRequestURI(), corrId(), ex.getSecurityEventId())
        );
    }

    @ExceptionHandler(AppExceptions.ConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(AppExceptions.ConflictException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(
                ApiErrorResponse.of(409, "Conflict", "RESOURCE_CONFLICT", ex.getMessage(), req.getRequestURI(), corrId())
        );
    }

    @ExceptionHandler(AppExceptions.AccountLockedException.class)
    public ResponseEntity<ApiErrorResponse> handleLocked(AppExceptions.AccountLockedException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.LOCKED).body(
                ApiErrorResponse.of(423, "Locked", "ACCOUNT_LOCKED", ex.getMessage(), req.getRequestURI(), corrId())
        );
    }

    @ExceptionHandler(AppExceptions.PaymentVerificationException.class)
    public ResponseEntity<ApiErrorResponse> handlePaymentVerification(AppExceptions.PaymentVerificationException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(
                ApiErrorResponse.withSecurityEvent(422, "Unprocessable Entity", "PAYMENT_VERIFICATION_FAILED",
                        ex.getMessage(), req.getRequestURI(), corrId(), ex.getSecurityEventId())
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            errors.put(fe.getField(), fe.getDefaultMessage());
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
                new ApiErrorResponse(Instant.now(), 400, "Bad Request", "VALIDATION_FAILED",
                        "Request validation failed.", req.getRequestURI(), corrId(), null, errors)
        );
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingHeader(MissingRequestHeaderException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
                ApiErrorResponse.of(400, "Bad Request", "MISSING_HEADER",
                        "Required header missing: " + ex.getHeaderName(), req.getRequestURI(), corrId())
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest req) {
        if (ex.getCause() instanceof UnrecognizedPropertyException upe) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
                    ApiErrorResponse.of(400, "Bad Request", "UNEXPECTED_FIELD",
                            "Unexpected or disallowed field supplied: " + upe.getPropertyName(), req.getRequestURI(), corrId())
            );
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
                ApiErrorResponse.of(400, "Bad Request", "MALFORMED_JSON", "Malformed JSON request payload.", req.getRequestURI(), corrId())
        );
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNoResource(org.springframework.web.servlet.resource.NoResourceFoundException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                ApiErrorResponse.of(404, "Not Found", "ENDPOINT_NOT_FOUND",
                        "Requested resource or endpoint is not available.", req.getRequestURI(), corrId())
        );
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleUnsupportedMedia(org.springframework.web.HttpMediaTypeNotSupportedException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(
                ApiErrorResponse.of(415, "Unsupported Media Type", "UNSUPPORTED_MEDIA_TYPE",
                        "Content-Type application/json is required.", req.getRequestURI(), corrId())
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleGeneric(Exception ex, HttpServletRequest req) {
        log.error("Unhandled server error on {} [correlationId={}]", req.getRequestURI(), corrId(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                ApiErrorResponse.of(500, "Internal Server Error", "INTERNAL_ERROR",
                        "An unexpected error occurred. Reference correlationId for support.", req.getRequestURI(), corrId())
        );
    }
}
