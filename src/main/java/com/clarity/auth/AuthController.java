package com.clarity.auth;

import com.clarity.auth.dto.*;
import com.clarity.household.entity.Household;
import com.clarity.household.entity.InviteToken;
import com.clarity.household.entity.User;
import com.clarity.household.entity.User.UserRole;
import com.clarity.household.repository.HouseholdRepository;
import com.clarity.household.repository.InviteTokenRepository;
import com.clarity.household.repository.UserRepository;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

/**
 * Authentication controller for CLAR-201.
 *
 * <h3>Endpoints</h3>
 * <ul>
 * <li>{@code POST /auth/register} – Create household + OWNER user</li>
 * <li>{@code POST /auth/login} – Validate credentials, return JWT</li>
 * <li>{@code POST /auth/invite} – Generate invite token (OWNER only)</li>
 * <li>{@code POST /auth/join} – Accept invite, create PARTNER user</li>
 * </ul>
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final UserRepository userRepository;
    private final HouseholdRepository householdRepository;
    private final InviteTokenRepository inviteTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(
            UserRepository userRepository,
            HouseholdRepository householdRepository,
            InviteTokenRepository inviteTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.householdRepository = householdRepository;
        this.inviteTokenRepository = inviteTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    // ── Register ────────────────────────────────────────────

    /**
     * Create a new household with the registering user as OWNER.
     */
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        // Check email uniqueness
        if (userRepository.findByEmail(request.email()).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("code", "EMAIL_TAKEN", "message", "Email already registered"));
        }

        // Create household
        Household household = new Household();
        household.setName(request.householdName());
        household = householdRepository.save(household);

        // Create OWNER user
        User user = new User();
        user.setHousehold(household);
        user.setEmail(request.email());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDisplayName(request.displayName());
        user.setRole(UserRole.OWNER);
        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        // Generate JWT
        String token = jwtService.generateToken(
                user.getId(), household.getId(), user.getRole().name());

        log.info("User registered: userId={}, household={}", user.getId(), household.getId());

        return ResponseEntity.status(HttpStatus.CREATED).body(new AuthResponse(
                token, user.getId(), household.getId(),
                user.getDisplayName(), user.getRole().name()));
    }

    // ── Login ───────────────────────────────────────────────

    /**
     * Validate credentials and return a JWT.
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElse(null);

        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", "INVALID_CREDENTIALS", "message", "Invalid email or password"));
        }

        if (!user.isActive()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("code", "ACCOUNT_DISABLED", "message", "Account is disabled"));
        }

        // Update last login
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        String token = jwtService.generateToken(
                user.getId(), user.getHousehold().getId(), user.getRole().name());

        log.info("User logged in: userId={}", user.getId());

        return ResponseEntity.ok(new AuthResponse(
                token, user.getId(), user.getHousehold().getId(),
                user.getDisplayName(), user.getRole().name()));
    }

    // ── Invite (OWNER only) ────────────────────────────────

    /**
     * Generate an invite token for a household.
     * Only the OWNER can generate invite tokens.
     */
    @PostMapping("/invite")
    public ResponseEntity<?> invite(@AuthenticationPrincipal ClarityPrincipal principal) {
        if (!"OWNER".equals(principal.role())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("code", "NOT_OWNER", "message", "Only the household owner can invite"));
        }

        InviteToken invite = new InviteToken();
        invite.setHouseholdId(principal.householdId());
        invite.setCreatedBy(principal.userId());
        invite.setToken(UUID.randomUUID().toString().replace("-", ""));
        invite.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));

        invite = inviteTokenRepository.save(invite);

        log.info("Invite token generated: household={}, token={}",
                principal.householdId(), invite.getToken());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new InviteResponse(invite.getToken(), invite.getExpiresAt()));
    }

    // ── Join (Accept Invite) ────────────────────────────────

    /**
     * Accept an invite token, creating a PARTNER user in that household.
     */
    @PostMapping("/join")
    public ResponseEntity<?> join(@Valid @RequestBody JoinRequest request) {
        // Validate token
        InviteToken invite = inviteTokenRepository.findByToken(request.inviteToken())
                .orElse(null);

        if (invite == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("code", "TOKEN_NOT_FOUND", "message", "Invalid invite token"));
        }

        if (invite.getUsedAt() != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("code", "TOKEN_USED", "message", "Invite token already used"));
        }

        if (invite.getExpiresAt().isBefore(Instant.now())) {
            return ResponseEntity.status(HttpStatus.GONE)
                    .body(Map.of("code", "TOKEN_EXPIRED", "message", "Invite token has expired"));
        }

        // Check email uniqueness
        if (userRepository.findByEmail(request.email()).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("code", "EMAIL_TAKEN", "message", "Email already registered"));
        }

        // Load household
        Household household = householdRepository.findById(invite.getHouseholdId())
                .orElseThrow(() -> new IllegalStateException("Household not found for invite"));

        // Create PARTNER user
        User user = new User();
        user.setHousehold(household);
        user.setEmail(request.email());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDisplayName(request.displayName());
        user.setRole(UserRole.PARTNER);
        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        // Mark token as used
        invite.setUsedBy(user.getId());
        invite.setUsedAt(Instant.now());
        inviteTokenRepository.save(invite);

        // Generate JWT
        String token = jwtService.generateToken(
                user.getId(), household.getId(), user.getRole().name());

        log.info("User joined via invite: userId={}, household={}", user.getId(), household.getId());

        return ResponseEntity.status(HttpStatus.CREATED).body(new AuthResponse(
                token, user.getId(), household.getId(),
                user.getDisplayName(), user.getRole().name()));
    }
}
