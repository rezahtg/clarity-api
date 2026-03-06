package com.clarity.financial.controller;

import com.clarity.auth.ClarityPrincipal;
import com.clarity.financial.dto.ActivitySummary;
import com.clarity.financial.dto.DashboardSummary;
import com.clarity.financial.dto.EditTransactionRequest;
import com.clarity.financial.dto.TransactionItem;
import com.clarity.financial.service.DashboardService;
import com.clarity.financial.service.EditTransactionService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Controller for Dashboard, Activity, and Transaction screens.
 *
 * <p>
 * CLAR-201: All endpoints now use {@code @AuthenticationPrincipal}
 * to extract the authenticated user from the JWT token.
 * </p>
 */
@RestController
public class DashboardController {

    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);

    private final DashboardService dashboardService;
    private final EditTransactionService editTransactionService;

    public DashboardController(DashboardService dashboardService,
            EditTransactionService editTransactionService) {
        this.dashboardService = dashboardService;
        this.editTransactionService = editTransactionService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardSummary> getDashboard(
            @AuthenticationPrincipal ClarityPrincipal principal) {
        log.debug("GET /dashboard householdId={}", principal.householdId());
        DashboardSummary summary = dashboardService.getDashboard(principal.householdId());
        return ResponseEntity.ok(summary);
    }

    @GetMapping("/activity")
    public ResponseEntity<ActivitySummary> getActivity(
            @AuthenticationPrincipal ClarityPrincipal principal) {
        log.debug("GET /activity householdId={}", principal.householdId());
        ActivitySummary summary = dashboardService.getActivity(principal.householdId());
        return ResponseEntity.ok(summary);
    }

    @GetMapping("/transactions")
    public ResponseEntity<List<TransactionItem>> getTransactions(
            @AuthenticationPrincipal ClarityPrincipal principal,
            @RequestParam(value = "limit", defaultValue = "200") int limit) {
        log.debug("GET /transactions householdId={} limit={}", principal.householdId(), limit);
        List<TransactionItem> items = dashboardService.getTransactions(principal.householdId(), limit);
        return ResponseEntity.ok(items);
    }

    /**
     * GET /transactions/{id} — CLAR-105: edit form prefill.
     */
    @GetMapping("/transactions/{id}")
    public ResponseEntity<TransactionItem> getTransactionById(@PathVariable UUID id) {
        log.debug("GET /transactions/{}", id);
        TransactionItem item = dashboardService.getTransactionById(id);
        return ResponseEntity.ok(item);
    }

    /**
     * PUT /transactions/{id} — CLAR-105: ledger-safe edit.
     */
    @PutMapping("/transactions/{id}")
    public ResponseEntity<TransactionItem> editTransaction(
            @AuthenticationPrincipal ClarityPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody EditTransactionRequest request) {
        log.info("PUT /transactions/{} householdId={}", id, principal.householdId());
        TransactionItem result = editTransactionService.editTransaction(
                id, request, principal.userId(), principal.householdId());
        return ResponseEntity.ok(result);
    }
}
