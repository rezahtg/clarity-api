package com.clarity.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for {@code POST /auth/register}.
 * Creates a new household with the registering user as OWNER.
 */
public record RegisterRequest(
        @NotBlank @Size(max = 100) String householdName,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 100) String password,
        @NotBlank @Size(max = 100) String displayName) {
}
