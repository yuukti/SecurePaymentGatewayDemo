package com.securepay.lab.user;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {}

    public record UserResponse(
            UUID id,
            String userCode,
            String email,
            String fullName,
            String phone,
            String address,
            boolean active,
            boolean mustChangePassword,
            int failedLoginAttempts,
            Instant lockedUntil,
            List<String> roles,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static UserResponse from(User u) {
            return new UserResponse(
                    u.getId(), u.getUserCode(), u.getEmail(), u.getFullName(),
                    u.getPhone(), u.getAddress(), u.isActive(), u.isMustChangePassword(),
                    u.getFailedLoginAttempts(), u.getLockedUntil(),
                    u.getRoles().stream().map(Role::getName).sorted().toList(),
                    u.getCreatedAt(), u.getUpdatedAt()
            );
        }
    }

    /**
     * Strict customer self-update DTO. Captures disallowed mass-assignment fields
     * (e.g., role, roles, userCode, customerId, active) so the service can reject and audit them.
     */
    public static class UpdateProfileRequest {
        @NotBlank @Size(max = 160)
        private String fullName;
        @Size(max = 32)
        private String phone;
        @Size(max = 500)
        private String address;

        private final Map<String, Object> unexpectedFields = new HashMap<>();

        @JsonAnySetter
        public void captureUnexpected(String key, Object value) {
            unexpectedFields.put(key, value);
        }

        public String getFullName() { return fullName; }
        public void setFullName(String fullName) { this.fullName = fullName; }
        public String getPhone() { return phone; }
        public void setPhone(String phone) { this.phone = phone; }
        public String getAddress() { return address; }
        public void setAddress(String address) { this.address = address; }
        public Map<String, Object> getUnexpectedFields() { return unexpectedFields; }
    }

    public record AdminCreateUserRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 10, max = 128) String password,
            @NotBlank @Size(max = 160) String fullName,
            @Size(max = 32) String phone,
            @Size(max = 500) String address,
            @NotBlank String role
    ) {}

    public record UpdateUserStatusRequest(boolean active) {}
}
