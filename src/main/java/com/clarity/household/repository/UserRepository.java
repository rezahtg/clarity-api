package com.clarity.household.repository;

import com.clarity.household.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link User} entities.
 */
@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    /** Find a user by email (used for login and registration uniqueness check). */
    Optional<User> findByEmail(String email);

    /** All active users in a household (CLAR-202: actor label visibility). */
    List<User> findByHouseholdIdAndActiveTrue(UUID householdId);

    /** Count of active users in a household — drives CLAR-202 actor label. */
    long countByHouseholdIdAndActiveTrue(UUID householdId);
}
