package com.clarity.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * JWT generation and validation service.
 *
 * <h3>Token Payload (Claims)</h3>
 * <ul>
 * <li>{@code sub} – userId (UUID string)</li>
 * <li>{@code householdId} – household UUID string</li>
 * <li>{@code role} – "OWNER" or "PARTNER"</li>
 * </ul>
 *
 * <p>
 * Uses HS256 (HMAC-SHA256) signing. The secret is loaded from
 * {@link JwtProperties}. Never expose the secret outside the backend.
 * </p>
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    static final String CLAIM_HOUSEHOLD_ID = "householdId";
    static final String CLAIM_ROLE = "role";

    private final JwtProperties properties;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
    }

    // ── Public API ───────────────────────────────────────────

    /**
     * Generate a signed JWT for an authenticated user.
     *
     * @param userId      the user's UUID
     * @param householdId the user's household UUID
     * @param role        "OWNER" or "PARTNER"
     * @return signed compact JWT string
     */
    public String generateToken(UUID userId, UUID householdId, String role) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(properties.getExpirySecs());

        return Jwts.builder()
                .subject(userId.toString())
                .claim(CLAIM_HOUSEHOLD_ID, householdId.toString())
                .claim(CLAIM_ROLE, role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey())
                .compact();
    }

    /**
     * Validate and parse a JWT, returning the extracted claims.
     *
     * @param token the raw Bearer token
     * @return parsed claims, or empty if invalid/expired
     */
    public Optional<ClarityPrincipal> validateToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            UUID userId = UUID.fromString(claims.getSubject());
            UUID householdId = UUID.fromString(claims.get(CLAIM_HOUSEHOLD_ID, String.class));
            String role = claims.get(CLAIM_ROLE, String.class);

            return Optional.of(new ClarityPrincipal(userId, householdId, role));
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("JWT validation failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    // ── Private ──────────────────────────────────────────────

    private SecretKey signingKey() {
        byte[] keyBytes = properties.getSecret().getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
