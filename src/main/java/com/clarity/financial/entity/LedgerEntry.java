package com.clarity.financial.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Double-entry ledger row. INSERT-ONLY – never updated or deleted.
 *
 * <h3>Why No {@code @ManyToOne} Relationships?</h3>
 * <p>
 * This entity deliberately uses raw UUID foreign keys instead of JPA
 * {@code @ManyToOne} relationships. This is an intentional architectural
 * decision for several reasons:
 * </p>
 * <ol>
 * <li><strong>Immutability enforcement:</strong> JPA managed relationships
 * enable cascading, dirty-checking, and proxy-loading – all of which
 * could accidentally trigger UPDATE statements. Since the DB trigger
 * {@code trg_ledger_immutable} will reject any UPDATE/DELETE, we avoid
 * the entire relationship machinery.</li>
 * <li><strong>N+1 prevention:</strong> With no {@code @ManyToOne}, loading
 * a list of ledger entries issues exactly ONE SQL query. There are no
 * lazy proxies that could trigger additional SELECT statements when
 * accessed. When we need the related Account or Transaction, we query
 * them explicitly via their repositories.</li>
 * <li><strong>Insert performance:</strong> Without relationship management,
 * Hibernate doesn't need to check the persistence context for referenced
 * entities before inserting. This makes bulk ledger inserts faster.</li>
 * </ol>
 *
 * <h3>Double-Entry Accounting</h3>
 * <p>
 * Every financial event produces exactly ONE ledger entry with a debit
 * account and a credit account for the same amount. The accounting equation
 * is: {@code Assets = Liabilities + Equity}.
 * </p>
 * <ul>
 * <li>For an EXPENSE: debit = expense category (virtual), credit = cash/bank
 * account</li>
 * <li>For an INCOME: debit = cash/bank account, credit = income category
 * (virtual)</li>
 * </ul>
 */
@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /**
     * FK to the transaction that generated this ledger entry.
     * Stored as raw UUID – intentionally NOT a JPA relationship.
     * See class-level Javadoc for the rationale.
     */
    @Column(name = "transaction_id", nullable = false, updatable = false)
    private UUID transactionId;

    /**
     * Account being debited (money "flows into" or is charged to).
     * Raw UUID – no JPA relationship to prevent N+1 and cascading.
     */
    @Column(name = "debit_account_id", nullable = false, updatable = false)
    private UUID debitAccountId;

    /**
     * Account being credited (money "flows out of" or is sourced from).
     * Raw UUID – no JPA relationship to prevent N+1 and cascading.
     */
    @Column(name = "credit_account_id", nullable = false, updatable = false)
    private UUID creditAccountId;

    /**
     * Amount transferred. Always positive – direction is determined by
     * which account is debited vs credited.
     * Mapped to PostgreSQL {@code numeric(18,2)}.
     */
    @Column(name = "amount", nullable = false, updatable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "entry_date", nullable = false, updatable = false)
    private Instant entryDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * All columns are marked {@code updatable = false} to reinforce
     * immutability at the JPA level. Combined with the DB trigger
     * {@code trg_ledger_immutable}, this provides defense-in-depth.
     */
    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.entryDate == null) {
            this.entryDate = now;
        }
        this.createdAt = now;
    }

    // ── Factory Method ──────────────────────────────────────

    /**
     * Creates a new ledger entry for a double-entry transaction.
     *
     * @param transactionId   the transaction that generated this entry
     * @param debitAccountId  the account being debited
     * @param creditAccountId the account being credited
     * @param amount          the transfer amount (must be positive)
     * @param entryDate       when the entry was recorded
     * @return a new, unsaved LedgerEntry
     */
    public static LedgerEntry create(UUID transactionId, UUID debitAccountId,
            UUID creditAccountId, BigDecimal amount,
            Instant entryDate) {
        LedgerEntry entry = new LedgerEntry();
        entry.transactionId = transactionId;
        entry.debitAccountId = debitAccountId;
        entry.creditAccountId = creditAccountId;
        entry.amount = amount;
        entry.entryDate = entryDate;
        return entry;
    }

    // ── Getters (no setters – immutable after creation) ─────

    public UUID getId() {
        return id;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public UUID getDebitAccountId() {
        return debitAccountId;
    }

    public UUID getCreditAccountId() {
        return creditAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Instant getEntryDate() {
        return entryDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
