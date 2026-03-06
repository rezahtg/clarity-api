package com.clarity.financial.controller;

import com.clarity.auth.ClarityPrincipal;
import com.clarity.financial.dto.QuickAddRequest;
import com.clarity.financial.dto.QuickAddResponse;
import com.clarity.financial.service.QuickTransactionService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller for the Quick Add endpoint.
 *
 * <p>
 * CLAR-201: Uses {@code @AuthenticationPrincipal} to extract the
 * authenticated user/household from the JWT.
 * </p>
 */
@RestController
@RequestMapping("/transactions")
public class QuickTransactionController {

    private static final Logger log = LoggerFactory.getLogger(QuickTransactionController.class);

    private final QuickTransactionService quickTransactionService;

    public QuickTransactionController(QuickTransactionService quickTransactionService) {
        this.quickTransactionService = quickTransactionService;
    }

    /**
     * Quick Add: create an expense or income in <5 seconds.
     */
    @PostMapping("/quick")
    public ResponseEntity<QuickAddResponse> quickAdd(
            @AuthenticationPrincipal ClarityPrincipal principal,
            @Valid @RequestBody QuickAddRequest request) {

        log.info("Quick Add request: amount={}, account={}, category={}",
                request.amount(), request.accountId(), request.categoryId());

        QuickAddResponse response = quickTransactionService.execute(
                request, principal.userId(), principal.householdId());

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
