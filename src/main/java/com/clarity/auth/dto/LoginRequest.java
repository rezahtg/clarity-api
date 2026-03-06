package com.clarity.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Request payload for {@code POST /auth/login}. */
public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password) {
}
