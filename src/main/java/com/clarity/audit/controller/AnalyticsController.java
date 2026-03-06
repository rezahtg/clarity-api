package com.clarity.audit.controller;

import com.clarity.audit.entity.AnalyticsEvent;
import com.clarity.audit.repository.AnalyticsEventRepository;
import com.clarity.auth.ClarityPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/**
 * CLAR-204: Analytics endpoint for frontend telemetry.
 *
 * <p>
 * Accepts lightweight events like {@code fastAdd_time_to_submit}
 * from the frontend. Authenticated — userId and householdId come
 * from the JWT principal.
 * </p>
 */
@RestController
@RequestMapping("/analytics")
public class AnalyticsController {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsController.class);

    private final AnalyticsEventRepository analyticsEventRepository;

    public AnalyticsController(AnalyticsEventRepository analyticsEventRepository) {
        this.analyticsEventRepository = analyticsEventRepository;
    }

    /**
     * POST /analytics — record a frontend telemetry event.
     */
    @PostMapping
    public ResponseEntity<Void> recordEvent(
            @AuthenticationPrincipal ClarityPrincipal principal,
            @Valid @RequestBody AnalyticsRequest request) {

        AnalyticsEvent event = AnalyticsEvent.create(
                principal.householdId(),
                principal.userId(),
                request.eventName(),
                request.payload());

        analyticsEventRepository.save(event);

        log.debug("Analytics event: name={}, userId={}", request.eventName(), principal.userId());

        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    /** Request body for POST /analytics. */
    public record AnalyticsRequest(
            @NotBlank String eventName,
            String payload) {
    }
}
