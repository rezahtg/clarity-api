package com.clarity.weekly.controller;

import com.clarity.auth.ClarityPrincipal;
import com.clarity.weekly.dto.WeeklyReviewResponse;
import com.clarity.weekly.service.WeeklyReviewService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST endpoints for weekly review.
 *
 * <p>
 * CLAR-201: Uses {@code @AuthenticationPrincipal} to extract the
 * authenticated user's household from the JWT.
 * </p>
 */
@RestController
@RequestMapping("/weekly-review")
public class WeeklyReviewController {

    private final WeeklyReviewService weeklyReviewService;

    public WeeklyReviewController(WeeklyReviewService weeklyReviewService) {
        this.weeklyReviewService = weeklyReviewService;
    }

    @GetMapping
    public ResponseEntity<WeeklyReviewResponse> getWeeklyReview(
            @AuthenticationPrincipal ClarityPrincipal principal) {
        WeeklyReviewResponse response = weeklyReviewService.getWeeklyReview(principal.householdId());
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/complete")
    public ResponseEntity<Void> completeReview(
            @AuthenticationPrincipal ClarityPrincipal principal) {
        weeklyReviewService.completeReview(principal.householdId());
        return ResponseEntity.noContent().build();
    }
}
