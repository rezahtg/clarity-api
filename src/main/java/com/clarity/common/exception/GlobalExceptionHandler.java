package com.clarity.common.exception;

import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

/**
 * Global exception handler for the Clarity API.
 *
 * <p>
 * Maps backend exceptions to client-safe error responses. Critical rules:
 * </p>
 * <ul>
 * <li>NEVER expose stack traces, DB version hashes, or internal state to the
 * client</li>
 * <li>Map {@code OptimisticLockingFailureException} to exactly:
 * {@code {"code": "ACCOUNT_CONFLICT", "message": "retry"}}</li>
 * <li>Map validation errors to structured field-level error messages</li>
 * <li>Map idempotency violations (duplicate key) to 409 Conflict</li>
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Handles optimistic locking failures.
     *
     * <p>
     * This occurs when two concurrent transactions try to update the same
     * account balance projection. The second one fails with a version mismatch.
     * The frontend should retry the request automatically.
     * </p>
     *
     * <p>
     * Response: {@code {"code": "ACCOUNT_CONFLICT", "message": "retry"}}
     * </p>
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, String>> handleOptimisticLock(
            ObjectOptimisticLockingFailureException ex) {
        log.warn("Optimistic locking failure: {}", ex.getMessage());

        Map<String, String> body = new HashMap<>();
        body.put("code", "ACCOUNT_CONFLICT");
        body.put("message", "retry");

        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    /**
     * Handles idempotency key violations (duplicate transaction submission).
     * Returns 409 Conflict – the frontend should treat this as a successful
     * submission (the first request went through).
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(
            DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());

        Map<String, String> body = new HashMap<>();

        if (ex.getMessage() != null && ex.getMessage().contains("idempotency_key")) {
            body.put("code", "DUPLICATE_REQUEST");
            body.put("message", "Transaction already processed");
            return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
        }

        body.put("code", "DATA_ERROR");
        body.put("message", "Invalid data submitted");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Handles entity not found exceptions (invalid account ID, category ID, etc.)
     */
    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(EntityNotFoundException ex) {
        log.warn("Entity not found: {}", ex.getMessage());

        Map<String, String> body = new HashMap<>();
        body.put("code", "NOT_FOUND");
        body.put("message", ex.getMessage());

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    /**
     * Handles Jakarta validation errors (e.g., missing amount, invalid idempotency
     * key).
     * Returns structured field-level errors.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(
            MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(error.getField(), error.getDefaultMessage());
        }

        Map<String, Object> body = new HashMap<>();
        body.put("code", "VALIDATION_ERROR");
        body.put("message", "Invalid input");
        body.put("errors", fieldErrors);

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Catch-all for unexpected errors.
     * NEVER exposes stack traces or internal details to the client.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleGeneric(Exception ex) {
        log.error("Unexpected error", ex);

        Map<String, String> body = new HashMap<>();
        body.put("code", "INTERNAL_ERROR");
        body.put("message", "An unexpected error occurred");

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
