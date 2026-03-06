package com.clarity.financial.repository;

import com.clarity.financial.entity.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link Transaction} entities.
 *
 * <p>
 * Uses JPQL {@code JOIN FETCH} for queries that need related entities,
 * preventing N+1 queries. The default Spring Data methods will load
 * the Transaction without joining (LAZY), which is optimal for
 * existence checks and simple lookups.
 * </p>
 */
@Repository
public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

  /**
   * Checks idempotency: does a transaction with this key already exist?
   * Very fast – hits the unique index, no joins needed.
   */
  boolean existsByIdempotencyKey(String idempotencyKey);

  /**
   * Find by idempotency key (for returning the existing transaction
   * when a duplicate request arrives).
   */
  Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

  /**
   * Paginated transaction list for a household, ordered by date descending.
   * Uses JOIN FETCH to eagerly load account and category in one query,
   * preventing N+1 when rendering the transaction list UI.
   */
  @Query("""
      SELECT t FROM Transaction t
      JOIN FETCH t.account
      JOIN FETCH t.category
      JOIN FETCH t.recordedBy
      WHERE t.household.id = :householdId
        AND t.deleted = false
      ORDER BY t.transactionDate DESC
      """)
  Page<Transaction> findByHouseholdWithDetails(
      @Param("householdId") UUID householdId, Pageable pageable);

  /**
   * Load a single transaction with all details for the edit flow.
   * Includes soft-deleted transactions so the edit service can
   * read the original before creating the reversal.
   */
  @Query("""
      SELECT t FROM Transaction t
      JOIN FETCH t.account
      JOIN FETCH t.category
      JOIN FETCH t.recordedBy
      WHERE t.id = :id
      """)
  Optional<Transaction> findByIdWithDetails(@Param("id") UUID id);

  /**
   * Paginated transactions within a date range for a household.
   * Used for weekly/monthly review screens.
   */
  @Query("""
      SELECT t FROM Transaction t
      JOIN FETCH t.account
      JOIN FETCH t.category
      WHERE t.household.id = :householdId
        AND t.transactionDate BETWEEN :startDate AND :endDate
        AND t.deleted = false
      ORDER BY t.transactionDate DESC
      """)
  Page<Transaction> findByHouseholdAndDateRange(
      @Param("householdId") UUID householdId,
      @Param("startDate") Instant startDate,
      @Param("endDate") Instant endDate,
      Pageable pageable);

  /**
   * Count transactions for a household on a given day.
   * Used by the retention engine to record daily activity.
   */
  @Query("""
      SELECT COUNT(t) FROM Transaction t
      WHERE t.household.id = :householdId
        AND t.transactionDate BETWEEN :dayStart AND :dayEnd
        AND t.deleted = false
      """)
  long countByHouseholdAndDay(
      @Param("householdId") UUID householdId,
      @Param("dayStart") Instant dayStart,
      @Param("dayEnd") Instant dayEnd);
}
