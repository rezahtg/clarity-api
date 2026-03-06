package com.clarity.auth.dto;

import java.util.UUID;

/** Response returned on successful login or registration. */
public record AuthResponse(
        String token,
        UUID userId,
        UUID householdId,
        String displayName,
        String role) {
}
