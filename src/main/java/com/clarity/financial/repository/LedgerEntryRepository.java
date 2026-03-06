package com.clarity.financial.repository;

import com.clarity.financial.entity.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Repository for {@link LedgerEntry} entities (INSERT-ONLY).
 *
 * <p>
 * This repository provides only read and insert operations. There are
 * intentionally NO update or delete methods exposed. While JPA's
 * {@code save()} method technically could trigger an UPDATE, the database
 * trigger {@code trg_ledger_immutable} will reject it, providing
 * defense-in-depth.
 * </p>
 *
 * <p>
 * Since LedgerEntry has no JPA relationships (only raw UUID FKs),
 * all queries here produce a single SQL statement with no N+1 risk.
 * </p>
 */
@Repository
public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    /**
     * Find all ledger entries for a given transaction.
     * Returns exactly 1 entry per transaction (debit + credit in one row).
     */
    List<LedgerEntry> findByTransactionId(UUID transactionId);

    /**
     * Find all entries where the given account was debited.
     * Useful for account statement / audit trail views.
     */
    List<LedgerEntry> findByDebitAccountId(UUID debitAccountId);

    /**
     * Find all entries where the given account was credited.
     */
    List<LedgerEntry> findByCreditAccountId(UUID creditAccountId);
}
