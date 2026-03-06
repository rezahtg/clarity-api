package com.clarity.financial.entity;

import com.clarity.common.entity.BaseEntity;
import com.clarity.household.entity.Household;
import com.clarity.household.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * User-facing expense or income record.
 *
 * <p>
 * Each transaction generates exactly one pair of {@link LedgerEntry} rows
 * (one debit, one credit). The transaction itself is the "human-readable"
 * record; the ledger entries are the "accounting-correct" records.
 * </p>
 *
 * <h3>Design Decisions</h3>
 * <ul>
 * <li>{@code @Version} enables optimistic locking – if two users try to
 * modify the same transaction concurrently, the second one gets
 * {@code OptimisticLockingFailureException} → mapped to frontend
 * message: "Account updated. Please retry."</li>
 * <li>{@code @ManyToOne(fetch = LAZY)} on all FK relationships prevents
 * N+1 queries. When listing transactions, Hibernate won't eagerly
 * join account/category/user unless explicitly fetched via JPQL
 * {@code JOIN FETCH}.</li>
 * <li>{@code idempotencyKey} prevents duplicate Fast Add submissions
 * (e.g., user double-taps submit).</li>
 * <li>There is deliberately NO {@code @OneToMany} back-reference to
 * {@link LedgerEntry}. Ledger entries are never loaded through the
 * transaction entity – they are queried independently when needed.
 * This prevents accidental cascading and keeps the transaction
 * entity lightweight.</li>
 * </ul>
 */
@Entity
@Table(name = "transactions")
public class Transaction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false, updatable = false)
    private Household household;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recorded_by", nullable = false, updatable = false)
    private User recordedBy;

    /**
     * Transaction amount in the account's currency.
     * Always positive – direction is determined by {@link #transactionType}.
     * Mapped to PostgreSQL {@code numeric(18,2)} to prevent floating-point errors.
     */
    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 10)
    private TransactionType transactionType = TransactionType.EXPENSE;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "transaction_date", nullable = false)
    private Instant transactionDate;

    /**
     * Client-generated idempotency key to prevent duplicate submissions.
     * The database enforces uniqueness – a second insert with the same key
     * will throw a constraint violation, caught by the global exception handler.
     */
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 64)
    private String idempotencyKey;

    /**
     * Optimistic lock version. Automatically incremented by JPA on every UPDATE.
     * Prevents lost-update races when two users modify the same transaction.
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /**
     * Soft-delete flag. True = logically deleted via an edit reversal.
     * The original ledger entries are never modified; a reversing entry
     * is inserted instead.
     */
    @Column(name = "is_deleted", nullable = false)
    private boolean deleted = false;

    /**
     * Points to the corrected replacement transaction (null if not edited).
     * Forms a linked list: original → replacement.
     */
    @Column(name = "replaced_by")
    private UUID replacedBy;

    // ── Transaction Type Enum ───────────────────────────────

    public enum TransactionType {
        EXPENSE, INCOME
    }

    // ── Getters & Setters ───────────────────────────────────

    public Household getHousehold() {
        return household;
    }

    public void setHousehold(Household household) {
        this.household = household;
    }

    public Account getAccount() {
        return account;
    }

    public void setAccount(Account account) {
        this.account = account;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public User getRecordedBy() {
        return recordedBy;
    }

    public void setRecordedBy(User recordedBy) {
        this.recordedBy = recordedBy;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public TransactionType getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(TransactionType transactionType) {
        this.transactionType = transactionType;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Instant getTransactionDate() {
        return transactionDate;
    }

    public void setTransactionDate(Instant transactionDate) {
        this.transactionDate = transactionDate;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public Long getVersion() {
        return version;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public UUID getReplacedBy() {
        return replacedBy;
    }

    public void setReplacedBy(UUID replacedBy) {
        this.replacedBy = replacedBy;
    }
}
