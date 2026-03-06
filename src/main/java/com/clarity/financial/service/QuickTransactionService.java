package com.clarity.financial.service;

import com.clarity.audit.entity.AuditEvent;
import com.clarity.audit.repository.AuditEventRepository;
import com.clarity.financial.dto.QuickAddRequest;
import com.clarity.financial.dto.QuickAddResponse;
import com.clarity.financial.entity.Account;
import com.clarity.financial.entity.Category;
import com.clarity.financial.entity.LedgerEntry;
import com.clarity.financial.entity.Transaction;
import com.clarity.financial.repository.AccountRepository;
import com.clarity.financial.repository.LedgerEntryRepository;
import com.clarity.financial.repository.TransactionRepository;
import com.clarity.projection.entity.AccountBalanceProjection;
import com.clarity.projection.repository.AccountBalanceProjectionRepository;
import com.clarity.retention.entity.HouseholdRetentionState;
import com.clarity.retention.repository.HouseholdRetentionStateRepository;
import com.clarity.retention.service.RetentionService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Core domain service for the Quick Add flow.
 *
 * <h3>Atomic Transaction Flow</h3>
 * <p>
 * The entire Quick Add operates inside a single {@code REPEATABLE_READ}
 * database transaction. If any step fails, the entire operation rolls back:
 * </p>
 * <ol>
 * <li><strong>Insert Transaction</strong> – the user-facing expense/income
 * record</li>
 * <li><strong>Insert LedgerEntry</strong> – the double-entry pair (debit +
 * credit
 * in a single row). One entry per the schema design where each row encodes
 * both sides of the accounting equation</li>
 * <li><strong>Update AccountBalanceProjection</strong> – atomic balance update
 * with optimistic locking:
 * {@code balance = balance + delta WHERE version = X}</li>
 * <li><strong>Insert AuditEvent</strong> – immutable audit trail record</li>
 * </ol>
 *
 * <h3>Why REPEATABLE_READ?</h3>
 * <p>
 * Prevents phantom reads during the projection update. Without it, Thread B
 * could read a stale balance between Thread A's ledger insert and projection
 * update, leading to a lost-update race. Combined with the optimistic lock
 * version check, this provides double protection against concurrent corruption.
 * </p>
 *
 * <h3>Double-Entry Accounting Model</h3>
 * <p>
 * For an EXPENSE of Rp50.000 from "Cash":
 * </p>
 * 
 * <pre>
 *   LedgerEntry: debit_account = SystemEquity, credit_account = Cash, amount = 50000
 *   Balance delta on Cash  = -50000 (money flows out)
 *   Balance delta on Equity = +50000 (expense tracked)
 * </pre>
 * <p>
 * For INCOME of Rp2.000.000 to "Bank":
 * </p>
 * 
 * <pre>
 *   LedgerEntry: debit_account = Bank, credit_account = SystemEquity, amount = 2000000
 *   Balance delta on Bank   = +2000000 (money flows in)
 *   Balance delta on Equity = -2000000 (income tracked)
 * </pre>
 */
@Service
public class QuickTransactionService {

        private static final Logger log = LoggerFactory.getLogger(QuickTransactionService.class);

        private final TransactionRepository transactionRepository;
        private final LedgerEntryRepository ledgerEntryRepository;
        private final AccountBalanceProjectionRepository projectionRepository;
        private final AccountRepository accountRepository;
        private final AuditEventRepository auditEventRepository;
        private final HouseholdRetentionStateRepository retentionStateRepository;
        private final RetentionService retentionService;
        private final EntityManager entityManager;

        public QuickTransactionService(
                        TransactionRepository transactionRepository,
                        LedgerEntryRepository ledgerEntryRepository,
                        AccountBalanceProjectionRepository projectionRepository,
                        AccountRepository accountRepository,
                        AuditEventRepository auditEventRepository,
                        HouseholdRetentionStateRepository retentionStateRepository,
                        RetentionService retentionService,
                        EntityManager entityManager) {
                this.transactionRepository = transactionRepository;
                this.ledgerEntryRepository = ledgerEntryRepository;
                this.projectionRepository = projectionRepository;
                this.accountRepository = accountRepository;
                this.auditEventRepository = auditEventRepository;
                this.retentionStateRepository = retentionStateRepository;
                this.retentionService = retentionService;
                this.entityManager = entityManager;
        }

        /**
         * Execute the Quick Add flow atomically.
         *
         * <p>
         * The entire method runs in a single {@code REPEATABLE_READ} transaction.
         * If the optimistic lock on the balance projection fails, Spring will throw
         * {@code ObjectOptimisticLockingFailureException}, which the
         * {@code GlobalExceptionHandler} maps to {@code ACCOUNT_CONFLICT}.
         * </p>
         *
         * @param request     the Quick Add form data
         * @param userId      the authenticated user's ID (from JWT)
         * @param householdId the user's household ID (from JWT/session)
         * @return QuickAddResponse with updatedBalance, streak, and todayNet
         */
        @Transactional(isolation = Isolation.REPEATABLE_READ)
        public QuickAddResponse execute(QuickAddRequest request, UUID userId, UUID householdId) {

                // ── 0. Idempotency Check ────────────────────────────
                // If this idempotency key already exists, return the existing result
                // without creating duplicates. This handles double-tap scenarios.
                if (transactionRepository.existsByIdempotencyKey(request.idempotencyKey())) {
                        log.info("Duplicate Quick Add detected: idempotencyKey={}", request.idempotencyKey());
                        return buildResponseFromExisting(request.accountId(), householdId);
                }

                // ── 1. Validate & Load References ───────────────────
                Account account = accountRepository.findById(request.accountId())
                                .orElseThrow(() -> new EntityNotFoundException(
                                                "Account not found: " + request.accountId()));

                // Find or create the household's SYSTEM equity account (double-entry
                // counterparty)
                Account equityAccount = accountRepository
                                .findByHouseholdIdAndAccountType(householdId, Account.AccountType.SYSTEM)
                                .orElseGet(() -> createSystemAccount(householdId));

                Transaction.TransactionType txType = Transaction.TransactionType
                                .valueOf(request.effectiveTransactionType());

                // ── 2. INSERT Transaction ───────────────────────────
                Transaction transaction = new Transaction();
                transaction.setHousehold(entityManager.getReference(
                                com.clarity.household.entity.Household.class, householdId));
                transaction.setAccount(account);
                transaction.setCategory(entityManager.getReference(Category.class, request.categoryId()));
                transaction.setRecordedBy(entityManager.getReference(
                                com.clarity.household.entity.User.class, userId));
                transaction.setAmount(request.amount());
                transaction.setTransactionType(txType);
                transaction.setDescription(request.description());
                transaction.setTransactionDate(Instant.now());
                transaction.setIdempotencyKey(request.idempotencyKey());

                transaction = transactionRepository.save(transaction);
                log.debug("Transaction created: id={}, amount={}", transaction.getId(), request.amount());

                // ── 3. INSERT LedgerEntries (double-entry pair) ─────
                // Each row encodes BOTH sides of the accounting equation.
                // For EXPENSE: debit=equity (expense tracking), credit=user account (money out)
                // For INCOME: debit=user account (money in), credit=equity (income tracking)
                UUID debitAccountId;
                UUID creditAccountId;

                if (txType == Transaction.TransactionType.EXPENSE) {
                        debitAccountId = equityAccount.getId(); // Expense tracked here
                        creditAccountId = account.getId(); // Money leaves this account
                } else {
                        debitAccountId = account.getId(); // Money enters this account
                        creditAccountId = equityAccount.getId(); // Income tracked here
                }

                LedgerEntry entry = LedgerEntry.create(
                                transaction.getId(), debitAccountId, creditAccountId,
                                request.amount(), transaction.getTransactionDate());
                ledgerEntryRepository.save(entry);
                log.debug("LedgerEntry created: debit={}, credit={}, amount={}",
                                debitAccountId, creditAccountId, request.amount());

                // ── 4. UPDATE AccountBalanceProjection (atomic) ─────
                // Uses the custom @Modifying query with optimistic lock check:
                // balance = balance + delta WHERE version = currentVersion
                // If version mismatch → 0 rows updated → we throw manually.
                BigDecimal delta = (txType == Transaction.TransactionType.EXPENSE)
                                ? request.amount().negate() // EXPENSE: balance decreases
                                : request.amount(); // INCOME: balance increases

                AccountBalanceProjection projection = projectionRepository
                                .findByAccountId(request.accountId())
                                .orElseGet(() -> initProjection(request.accountId(), householdId));

                int updated = projectionRepository.updateBalanceAtomically(
                                request.accountId(), delta, projection.getVersion());

                if (updated == 0) {
                        // Version mismatch: another concurrent transaction updated this balance.
                        // Throw the standard Spring OCC exception for GlobalExceptionHandler.
                        throw new ObjectOptimisticLockingFailureException(
                                        AccountBalanceProjection.class.getSimpleName(),
                                        projection.getId());
                }

                // Refresh projection to get the new balance for the response
                entityManager.clear(); // Clear persistence context to force fresh read
                BigDecimal updatedBalance = projectionRepository
                                .findByAccountId(request.accountId())
                                .map(AccountBalanceProjection::getBalance)
                                .orElse(BigDecimal.ZERO);

                log.debug("Balance updated: account={}, delta={}, newBalance={}",
                                request.accountId(), delta, updatedBalance);

                // ── 5. INSERT AuditEvent ────────────────────────────
                String auditPayload = String.format(
                                "{\"amount\":\"%s\",\"accountId\":\"%s\",\"categoryId\":\"%s\",\"type\":\"%s\"}",
                                request.amount(), request.accountId(), request.categoryId(), txType);

                AuditEvent audit = AuditEvent.create(
                                householdId, userId, "QUICK_ADD", "TRANSACTION",
                                transaction.getId(), auditPayload);
                auditEventRepository.save(audit);

                // ── 6. Async Retention Signal ───────────────────────
                // Registers a post-commit hook so the UPSERT fires ONLY after the
                // financial transaction has committed successfully.
                //
                // WHY afterCommit and not a direct call?
                // - If we called retentionService.recordDailyActivity() here directly,
                // it would fire even if the transaction later rolls back (e.g. due to
                // a constraint violation after this point). The afterCommit hook
                // guarantees financial integrity comes first.
                // - The @Async on recordDailyActivity means it runs in a separate thread
                // and the Quick Add response is returned to the user without waiting.
                final UUID finalHouseholdId = householdId;
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                                retentionService.recordDailyActivity(finalHouseholdId);
                        }
                });

                // ── 7. Build Response ───────────────────────────────
                // CLAR-103: The user just logged a transaction, so streak MUST be ≥ 1.
                // The async recompute may not have finished yet, so we floor it here.
                int streak = retentionStateRepository
                                .findByHouseholdId(householdId)
                                .map(HouseholdRetentionState::getCurrentStreak)
                                .orElse(0);
                streak = Math.max(streak, 1);

                BigDecimal todayNet = computeTodayNet(householdId);

                log.info("Quick Add complete: txId={}, balance={}, streak={}, todayNet={}",
                                transaction.getId(), updatedBalance, streak, todayNet);

                return new QuickAddResponse(updatedBalance, streak, todayNet);
        }

        // ── Private Helpers ─────────────────────────────────────

        /**
         * Computes today's net spending for the household.
         * Positive = net income, negative = net spending.
         */
        private BigDecimal computeTodayNet(UUID householdId) {
                LocalDate today = LocalDate.now(ZoneOffset.UTC);
                Instant dayStart = today.atStartOfDay(ZoneOffset.UTC).toInstant();
                Instant dayEnd = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

                return transactionRepository.findByHouseholdWithDetails(householdId,
                                org.springframework.data.domain.Pageable.unpaged())
                                .stream()
                                .filter(t -> !t.getTransactionDate().isBefore(dayStart)
                                                && t.getTransactionDate().isBefore(dayEnd))
                                .map(t -> t.getTransactionType() == Transaction.TransactionType.INCOME
                                                ? t.getAmount()
                                                : t.getAmount().negate())
                                .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        /**
         * Builds a response from existing data (for idempotent duplicate requests).
         */
        private QuickAddResponse buildResponseFromExisting(UUID accountId, UUID householdId) {
                BigDecimal balance = projectionRepository.findByAccountId(accountId)
                                .map(AccountBalanceProjection::getBalance)
                                .orElse(BigDecimal.ZERO);
                int streak = retentionStateRepository.findByHouseholdId(householdId)
                                .map(HouseholdRetentionState::getCurrentStreak)
                                .orElse(0);
                BigDecimal todayNet = computeTodayNet(householdId);
                return new QuickAddResponse(balance, streak, todayNet);
        }

        /**
         * Creates the household's SYSTEM equity account (auto-provisioned).
         * This account is the double-entry counterparty for all expense/income entries.
         */
        private Account createSystemAccount(UUID householdId) {
                Account system = new Account();
                system.setHousehold(entityManager.getReference(
                                com.clarity.household.entity.Household.class, householdId));
                system.setName("System Equity");
                system.setAccountType(Account.AccountType.SYSTEM);
                system.setCurrency("IDR");
                return accountRepository.save(system);
        }

        /**
         * Initializes a balance projection for a new account (first transaction).
         */
        private AccountBalanceProjection initProjection(UUID accountId, UUID householdId) {
                AccountBalanceProjection projection = AccountBalanceProjection.createForAccount(accountId, householdId);
                return projectionRepository.save(projection);
        }
}
