package com.clarity.retention.scheduler;

import com.clarity.audit.entity.AuditEvent;
import com.clarity.audit.repository.AuditEventRepository;
import com.clarity.household.entity.Household;
import com.clarity.household.repository.HouseholdRepository;
import com.clarity.retention.entity.HouseholdRetentionState;
import com.clarity.retention.entity.HouseholdRetentionState.RetentionState;
import com.clarity.retention.repository.HouseholdDailyActivityRepository;
import com.clarity.retention.repository.HouseholdRetentionStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

/**
 * CLAR-203: Evening reminder scheduler.
 *
 * <h3>Algorithm</h3>
 * <ol>
 * <li>Runs every hour at :00</li>
 * <li>For each household: check if current hour in household's TZ == 20 (8
 * PM)</li>
 * <li>If 8 PM → check: no activity today AND retention state != AT_RISK</li>
 * <li>If eligible → record {@code REMINDER_SENT} audit event</li>
 * </ol>
 *
 * <h3>Why Hourly?</h3>
 * <p>
 * A single cron can't express "8 PM in each household's timezone".
 * Running hourly and filtering by TZ handles all timezones with one scheduler.
 * </p>
 *
 * <h3>Notification Transport</h3>
 * <p>
 * Currently logs the event and records it in audit_event.
 * Actual push notification dispatch (FCM, email) is a future concern —
 * the audit event acts as the trigger/record.
 * </p>
 */
@Component
public class ReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);
    private static final int REMINDER_HOUR = 20; // 8 PM

    private final HouseholdRepository householdRepository;
    private final HouseholdRetentionStateRepository retentionStateRepository;
    private final HouseholdDailyActivityRepository dailyActivityRepository;
    private final AuditEventRepository auditEventRepository;

    public ReminderScheduler(
            HouseholdRepository householdRepository,
            HouseholdRetentionStateRepository retentionStateRepository,
            HouseholdDailyActivityRepository dailyActivityRepository,
            AuditEventRepository auditEventRepository) {
        this.householdRepository = householdRepository;
        this.retentionStateRepository = retentionStateRepository;
        this.dailyActivityRepository = dailyActivityRepository;
        this.auditEventRepository = auditEventRepository;
    }

    /**
     * Hourly check: is it 8 PM in any household's timezone?
     * Cron: every hour at :00.
     */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void checkAndSendReminders() {
        log.debug("Reminder scheduler tick at {}", java.time.Instant.now());

        int sent = 0;
        int skipped = 0;

        for (Household household : householdRepository.findAll()) {
            try {
                if (shouldSendReminder(household)) {
                    recordReminderSent(household.getId());
                    sent++;
                } else {
                    skipped++;
                }
            } catch (Exception e) {
                log.warn("Reminder check failed for household={}: {}",
                        household.getId(), e.getMessage());
            }
        }

        if (sent > 0) {
            log.info("Reminders sent: {}, skipped: {}", sent, skipped);
        }
    }

    // ── Private Helpers ──────────────────────────────────────

    private boolean shouldSendReminder(Household household) {
        // 1. Is it 8 PM in the household's timezone?
        ZoneId zone;
        try {
            zone = ZoneId.of(household.getTimezone());
        } catch (Exception e) {
            zone = ZoneId.of("Asia/Jakarta"); // fallback
        }

        ZonedDateTime nowInHouseholdTZ = ZonedDateTime.now(zone);
        if (nowInHouseholdTZ.getHour() != REMINDER_HOUR) {
            return false;
        }

        UUID householdId = household.getId();
        LocalDate todayInHouseholdTZ = nowInHouseholdTZ.toLocalDate();

        // 2. Was there activity today?
        boolean activeToday = dailyActivityRepository
                .existsByHouseholdIdAndActivityDate(householdId, todayInHouseholdTZ);
        if (activeToday) {
            return false; // Already logged — no need to remind
        }

        // 3. Is the household AT_RISK (dormant equivalent)?
        RetentionState state = retentionStateRepository
                .findByHouseholdId(householdId)
                .map(HouseholdRetentionState::getState)
                .orElse(RetentionState.DAILY_ACTIVE);

        if (state == RetentionState.AT_RISK) {
            return false; // Don't pester disengaged users
        }

        return true;
    }

    private void recordReminderSent(UUID householdId) {
        AuditEvent audit = AuditEvent.create(
                householdId,
                null, // system-generated, no actor
                "REMINDER_SENT",
                "HOUSEHOLD",
                householdId,
                "{\"trigger\":\"8pm_no_activity\"}");

        auditEventRepository.save(audit);

        log.info("Reminder sent for household={}", householdId);
    }
}
