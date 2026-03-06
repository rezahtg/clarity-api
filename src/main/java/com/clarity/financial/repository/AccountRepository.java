package com.clarity.financial.repository;

import com.clarity.financial.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link Account} entities.
 */
@Repository
public interface AccountRepository extends JpaRepository<Account, UUID> {

    List<Account> findByHouseholdIdAndActiveTrue(UUID householdId);

    /**
     * Find the household's SYSTEM equity account (counterparty for double-entry).
     */
    Optional<Account> findByHouseholdIdAndAccountType(UUID householdId, Account.AccountType accountType);
}
