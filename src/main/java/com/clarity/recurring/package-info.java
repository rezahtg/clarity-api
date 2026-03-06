/**
 * Recurring module – Recurring expense/income rule engine.
 *
 * <p>
 * Manages {@code recurring_rule} definitions and generates
 * {@code recurring_instance} records with idempotency keys to
 * prevent duplicate transaction creation.
 * </p>
 */
package com.clarity.recurring;
