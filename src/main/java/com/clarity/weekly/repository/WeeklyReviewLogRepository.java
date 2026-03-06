package com.clarity.weekly.repository;

import com.clarity.weekly.entity.WeeklyReviewLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WeeklyReviewLogRepository extends JpaRepository<WeeklyReviewLog, UUID> {

    Optional<WeeklyReviewLog> findByHouseholdIdAndWeekStartDate(
            UUID householdId, LocalDate weekStartDate);
}
