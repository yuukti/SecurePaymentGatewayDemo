package com.securepay.lab.common;

public final class AppExceptions {
    private AppExceptions() {}

    public static class ResourceNotFoundException extends RuntimeException {
        public ResourceNotFoundException(String message) { super(message); }
    }

    public static class BadRequestException extends RuntimeException {
        private final String securityEventId;
        public BadRequestException(String message) { this(message, null); }
        public BadRequestException(String message, String securityEventId) {
            super(message);
            this.securityEventId = securityEventId;
        }
        public String getSecurityEventId() { return securityEventId; }
    }

    public static class ForbiddenAccessException extends RuntimeException {
        private final String securityEventId;
        public ForbiddenAccessException(String message) { this(message, null); }
        public ForbiddenAccessException(String message, String securityEventId) {
            super(message);
            this.securityEventId = securityEventId;
        }
        public String getSecurityEventId() { return securityEventId; }
    }

    public static class UnauthorizedException extends RuntimeException {
        private final String securityEventId;
        public UnauthorizedException(String message) { this(message, null); }
        public UnauthorizedException(String message, String securityEventId) {
            super(message);
            this.securityEventId = securityEventId;
        }
        public String getSecurityEventId() { return securityEventId; }
    }

    public static class ConflictException extends RuntimeException {
        public ConflictException(String message) { super(message); }
    }

    public static class AccountLockedException extends RuntimeException {
        public AccountLockedException(String message) { super(message); }
    }

    public static class PaymentVerificationException extends RuntimeException {
        private final String securityEventId;
        public PaymentVerificationException(String message, String securityEventId) {
            super(message);
            this.securityEventId = securityEventId;
        }
        public String getSecurityEventId() { return securityEventId; }
    }
}
