package com.clarity.auth.dto;

import java.time.Instant;

/** Response returned when an OWNER generates an invite link. */
public record InviteResponse(
        String inviteToken,
        Instant expiresAt) {
}
