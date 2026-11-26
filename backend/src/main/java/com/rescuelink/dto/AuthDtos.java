package com.rescuelink.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Request/response bodies for {@code /api/auth}. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Size(max = 128) String password) {
    }

    /** Returned by login and {@code /auth/me}; {@code token} is null for {@code /auth/me}. */
    public record SessionResponse(
            String token,
            Instant expiresAt,
            String username,
            String displayName,
            String role,
            String ambulanceId) {
    }
}
