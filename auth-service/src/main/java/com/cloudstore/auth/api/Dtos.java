package com.cloudstore.auth.api;

import com.cloudstore.common.security.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class Dtos {

    private Dtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 200) String tenantName,
            @NotBlank @Pattern(regexp = "[a-z0-9-]{3,64}") String tenantSlug,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 10, max = 128) String password,
            @Size(max = 200) String displayName) {
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Size(min = 10, max = 128) String newPassword) {
    }

    public record TokenResponse(String accessToken, String refreshToken, long expiresIn, String tokenType) {
        public static TokenResponse bearer(String access, String refresh, long expiresIn) {
            return new TokenResponse(access, refresh, expiresIn, "Bearer");
        }
    }

    public record UserView(UUID id, UUID tenantId, String email, String displayName, Role role,
                           String status, Instant createdAt, Instant lastLoginAt) {
    }

    public record TenantView(UUID id, String name, String slug, String storageClass, long quotaBytes,
                             Instant createdAt) {
    }

    public record UpdateTenantRequest(@NotBlank @Size(max = 200) String name) {
    }

    public record CreateUserRequest(@NotBlank @Email String email, @Size(max = 200) String displayName,
                                    @NotBlank @Size(min = 10, max = 128) String temporaryPassword,
                                    @NotNull Role role) {
    }

    public record ChangeRoleRequest(@NotNull Role role) {
    }
}
