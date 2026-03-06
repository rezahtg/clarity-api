package com.clarity.projection.repository;

import com.clarity.projection.entity.AccountBalanceProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link AccountBalanceProjection}.
 *
 * <h3>Critical: Atomic Balance Update</h3>
 * <p>
 * The {@link #updateBalanceAtomically} method is the ONLY way to mutate
 * account balances in production. It uses a native SQL query with an
 * optimistic lock check: {@code WHERE version = :currentVersion}.
 * </p>
 *
 * <p>
 * If the version doesn't match (another thread updated the balance first),
 * the query returns 0 rows affected. The calling service detects this and
 * either retries or throws {@code OptimisticLockingFailureException},
 * which the global exception handler maps to: "Account updated. Please retry."
 * </p>
 *
 * <p>
 * This approach is safer than JPA's built-in {@code @Version} handling
 * because it uses a single atomic SQL statement (no read-modify-write cycle),
 * reducing the race window to the database's row-level lock duration.
 * </p>
 */
@Repository
public interface AccountBalanceProjectionRepository
        extends JpaRepository<AccountBalanceProjection, UUID> {

    /**
     * Find projection by account ID (unique).
     */
    Optional<AccountBalanceProjection> findByAccountId(UUID accountId);

    /**
     * Find all projections for a household (for dashboard balance summary).
     */
    List<AccountBalanceProjection> findByHouseholdId(UUID householdId);

    /**
     * Atomically update the account balance using optimistic locking.
     *
     * <p>
     * This is the core financial operation. It runs inside the same
     * DB transaction as the ledger entry insert, ensuring ACID consistency:
     * </p>
     * 
     * <pre>
     *   BEGIN TRANSACTION
     *     1. INSERT INTO ledger_entries (...)
     *     2. UPDATE account_balance_projection
     *        SET balance = balance + delta,
     *            version = version + 1,
     *            last_updated_at = now()
     *        WHERE account_id = ? AND version = ?
     *   COMMIT
     * </pre>
     *
     * <p>
     * If the version check fails (returns 0 rows updated), it means
     * another concurrent transaction modified this balance. The service
     * layer should catch this and retry.
     * </p>
     *
     * @param accountId      the account whose balance to update
     * @param delta          the amount to add (positive) or subtract (negative)
     * @param currentVersion the expected version (optimistic lock check)
     * @return number of rows updated: 1 = success, 0 = version mismatch (stale
     *         data)
     */
    @Modifying
    @Query(value = """
            UPDATE account_balance_projection
            SET balance = balance + :delta,
                version = version + 1,
                last_updated_at = now()
            WHERE account_id = :accountId
              AND version = :currentVersion
            """, nativeQuery = true)
    int updateBalanceAtomically(
            @Param("accountId") UUID accountId,
            @Param("delta") BigDecimal delta,
            @Param("currentVersion") Long currentVersion);
}
