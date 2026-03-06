/**
 * Retention module – Behavioral state machine for household engagement.
 *
 * <p>
 * Tracks streaks and computes retention state (DAILY_ACTIVE, MILDLY_INACTIVE,
 * AT_RISK) via nightly scheduled jobs. Never computed dynamically on read.
 * </p>
 */
package com.clarity.retention;
