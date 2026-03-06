package com.clarity.household.repository;

import com.clarity.household.entity.Household;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/**
 * Repository for {@link Household} entities.
 */
@Repository
public interface HouseholdRepository extends JpaRepository<Household, UUID> {
}
