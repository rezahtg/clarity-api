package com.clarity.auth;

import java.util.UUID;

/**
 * Immutable principal extracted from a validated JWT.
 *
 * <p>
 * Stored in {@code SecurityContextHolder} after a successful token validation.
 * Injected into controller methods via
 * {@code @AuthenticationPrincipal ClarityPrincipal}.
 * </p>
 */
public record ClarityPrincipal(
        UUID userId,
        UUID householdId,
        String role) {
}
