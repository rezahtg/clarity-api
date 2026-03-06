package com.clarity.household.repository;

import com.clarity.household.entity.InviteToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link InviteToken} entities.
 */
@Repository
public interface InviteTokenRepository extends JpaRepository<InviteToken, UUID> {

    /** Look up an invite token by its string value (for redemption). */
    Optional<InviteToken> findByToken(String token);
}
