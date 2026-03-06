package com.clarity.retention.repository;

import com.clarity.retention.entity.HouseholdRetentionState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link HouseholdRetentionState} (one row per household).
 */
@Repository
public interface HouseholdRetentionStateRepository
        extends JpaRepository<HouseholdRetentionState, UUID> {

    Optional<HouseholdRetentionState> findByHouseholdId(UUID householdId);
}
