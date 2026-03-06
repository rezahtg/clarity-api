package com.clarity.financial.service;

import com.clarity.audit.entity.AuditEvent;
import com.clarity.audit.repository.AuditEventRepository;
import com.clarity.financial.dto.EditTransactionRequest;
import com.clarity.financial.dto.TransactionItem;
import com.clarity.financial.entity.Account;
import com.clarity.financial.entity.Category;
import com.clarity.financial.entity.LedgerEntry;
import com.clarity.financial.entity.Transaction;
import com.clarity.financial.repository.AccountRepository;
import com.clarity.financial.repository.LedgerEntryRepository;
import com.clarity.financial.repository.TransactionRepository;
import com.clarity.projection.entity.AccountBalanceProjection;
import com.clarity.projection.repository.AccountBalanceProjectionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * CLAR-105: Ledger-safe transaction edit service.
 *
 * <h3>Invariant: ledger_entries is INSERT-ONLY</h3>
 * <p>
 * This service NEVER updates or deletes existing ledger entries.
 * Instead, it uses the double-entry reversal pattern:
 * </p>
 * <ol>
 * <li>Soft-delete the original transaction ({@code is_deleted = true})</li>
 * <li>Insert a <strong>reversing</strong> ledger entry (debit↔credit
 * swapped)</li>
 * <li>Insert a new corrected transaction</li>
 * <li>Insert new ledger entries for the corrected transaction</li>
 * <li>Atomically update account_balance_projection with net delta</li>
 * <li>Insert an audit event recording the edit</li>
 * </ol>
 *
 * <p>
 * All 6 steps run inside a single {@code REPEATABLE_READ} transaction.
 * If any step fails, the entire operation rolls back atomically.
 * </p>
 */
@Service
public class EditTransactionService {

        private static final Logger log = LoggerFactory.getLogger(EditTransactionService.class);

        private final TransactionRepository transactionRepository;
        private final LedgerEntryRepository ledgerEntryRepository;
        private final AccountBalanceProjectionRepository projectionRepository;
        private final AccountRepository accountRepository;
        private final AuditEventRepository auditEventRepository;
        private final EntityManager entityManager;

        public EditTransactionService(
                        TransactionRepository transactionRepository,
                        LedgerEntryRepository ledgerEntryRepository,
                        AccountBalanceProjectionRepository projectionRepository,
                        AccountRepository accountRepository,
                        AuditEventRepository auditEventRepository,
                        EntityManager entityManager) {
                this.transactionRepository = transactionRepository;
                this.ledgerEntryRepository = ledgerEntryRepository;
                this.projectionRepository = projectionRepository;
                this.accountRepository = accountRepository;
                this.auditEventRepository = auditEventRepository;
                this.entityManager = entityManager;
        }

        /**
         * Edit a transaction using the ledger-safe reversal pattern.
         *
         * @param transactionId the original transaction to edit
         * @param request       the corrected values
         * @param userId        the authenticated user (from JWT)
         * @param householdId   the user's household (from JWT)
         * @return the new corrected TransactionItem DTO
         */
        @Transactional(isolation = Isolation.REPEATABLE_READ)
        public TransactionItem editTransaction(UUID transactionId, EditTransactionRequest request,
                        UUID userId, UUID householdId) {

                // ── 1. LOAD original transaction ────────────────────────
                Transaction original = transactionRepository.findByIdWithDetails(transactionId)
                                .orElseThrow(() -> new EntityNotFoundException(
                                                "Transaction not found: " + transactionId));

                if (original.isDeleted()) {
                        throw new IllegalStateException(
                                        "Cannot edit a deleted transaction: " + transactionId);
                }

                // Verify household ownership
                if (!original.getHousehold().getId().equals(householdId)) {
                        throw new IllegalStateException(
                                        "Transaction does not belong to this household");
                }

                // ── 2. SOFT-DELETE original ─────────────────────────────
                original.setDeleted(true);
                transactionRepository.save(original);
                log.debug("Soft-deleted original transaction: id={}", transactionId);

                // ── 3. INSERT reversing ledger entry ────────────────────
                // Find the original ledger entry and swap debit↔credit.
                // This "undoes" the financial effect without touching existing rows.
                List<LedgerEntry> originalEntries = ledgerEntryRepository.findByTransactionId(transactionId);
                if (originalEntries.isEmpty()) {
                        throw new IllegalStateException(
                                        "No ledger entries found for transaction: " + transactionId);
                }

                LedgerEntry originalEntry = originalEntries.get(0);

                // Reversing entry: swap debit and credit accounts
                LedgerEntry reversalEntry = LedgerEntry.create(
                                transactionId, // linked to original txn
                                originalEntry.getCreditAccountId(), // was credit → now debit
                                originalEntry.getDebitAccountId(), // was debit → now credit
                                originalEntry.getAmount(),
                                Instant.now());
                ledgerEntryRepository.save(reversalEntry);
                log.debug("Reversal ledger entry created: debit={}, credit={}, amount={}",
                                reversalEntry.getDebitAccountId(), reversalEntry.getCreditAccountId(),
                                reversalEntry.getAmount());

                // ── 4. INSERT new corrected transaction ─────────────────
                Account newAccount = accountRepository.findById(request.accountId())
                                .orElseThrow(() -> new EntityNotFoundException(
                                                "Account not found: " + request.accountId()));

                Account equityAccount = accountRepository
                                .findByHouseholdIdAndAccountType(householdId, Account.AccountType.SYSTEM)
                                .orElseThrow(() -> new IllegalStateException(
                                                "System equity account not found for household: " + householdId));

                Transaction.TransactionType newTxType = Transaction.TransactionType
                                .valueOf(request.effectiveTransactionType());

                Transaction newTransaction = new Transaction();
                newTransaction.setHousehold(entityManager.getReference(
                                com.clarity.household.entity.Household.class, householdId));
                newTransaction.setAccount(newAccount);
                newTransaction.setCategory(entityManager.getReference(Category.class, request.categoryId()));
                newTransaction.setRecordedBy(entityManager.getReference(
                                com.clarity.household.entity.User.class, userId));
                newTransaction.setAmount(request.amount());
                newTransaction.setTransactionType(newTxType);
                newTransaction.setDescription(request.description());
                newTransaction.setTransactionDate(original.getTransactionDate()); // preserve original date
                newTransaction.setIdempotencyKey("edit-" + transactionId + "-" + Instant.now().toEpochMilli());

                newTransaction = transactionRepository.save(newTransaction);
                log.debug("New corrected transaction created: id={}", newTransaction.getId());

                // Link original → replacement
                original.setReplacedBy(newTransaction.getId());
                transactionRepository.save(original);

                // ── 5. INSERT new ledger entry ──────────────────────────
                UUID newDebitId;
                UUID newCreditId;

                if (newTxType == Transaction.TransactionType.EXPENSE) {
                        newDebitId = equityAccount.getId();
                        newCreditId = newAccount.getId();
                } else {
                        newDebitId = newAccount.getId();
                        newCreditId = equityAccount.getId();
                }

                LedgerEntry newEntry = LedgerEntry.create(
                                newTransaction.getId(), newDebitId, newCreditId,
                                request.amount(), newTransaction.getTransactionDate());
                ledgerEntryRepository.save(newEntry);
                log.debug("New ledger entry created: debit={}, credit={}, amount={}",
                                newDebitId, newCreditId, request.amount());

                // Capture original values BEFORE any persistence context changes
                // (projection update flushes and detaches entities)
                UUID originalAccountId = original.getAccount().getId();
                UUID originalCategoryId = original.getCategory().getId();
                BigDecimal originalAmount = original.getAmount();
                Transaction.TransactionType originalTxType = original.getTransactionType();

                // ── 6. ATOMIC projection update ─────────────────────────
                // Compute net delta: undo original + apply new
                BigDecimal reversalDelta = computeBalanceDelta(
                                originalEntry, originalAccountId);
                BigDecimal newDelta = computeNewBalanceDelta(
                                newTxType, newAccount.getId(), equityAccount.getId(), request.amount(),
                                newAccount.getId());

                // If the account changed, we need two projection updates
                UUID newAccountId = newAccount.getId();

                if (originalAccountId.equals(newAccountId)) {
                        // Same account: single atomic update with net delta
                        BigDecimal netDelta = reversalDelta.add(newDelta);
                        updateProjectionAtomically(originalAccountId, netDelta, householdId);
                } else {
                        // Different accounts: reverse on old, apply on new
                        updateProjectionAtomically(originalAccountId, reversalDelta, householdId);
                        updateProjectionAtomically(newAccountId, newDelta, householdId);
                }

                // ── 7. INSERT audit event ───────────────────────────────
                String auditPayload = String.format(
                                "{\"action\":\"EDIT\","
                                                + "\"originalId\":\"%s\","
                                                + "\"newId\":\"%s\","
                                                + "\"before\":{\"amount\":\"%s\",\"accountId\":\"%s\",\"categoryId\":\"%s\",\"type\":\"%s\"},"
                                                + "\"after\":{\"amount\":\"%s\",\"accountId\":\"%s\",\"categoryId\":\"%s\",\"type\":\"%s\"}}",
                                transactionId, newTransaction.getId(),
                                originalAmount, originalAccountId,
                                originalCategoryId, originalTxType,
                                request.amount(), request.accountId(),
                                request.categoryId(), newTxType);

                AuditEvent audit = AuditEvent.create(
                                householdId, userId, "TRANSACTION_EDIT", "TRANSACTION",
                                newTransaction.getId(), auditPayload);
                auditEventRepository.save(audit);

                log.info("Transaction edited: originalId={}, newId={}, before={}, after={}",
                                transactionId, newTransaction.getId(), original.getAmount(), request.amount());

                // ── 8. Build response ───────────────────────────────────
                // Reload the new transaction with all relationships for the DTO
                Transaction reloaded = transactionRepository.findByIdWithDetails(newTransaction.getId())
                                .orElseThrow();

                return new TransactionItem(
                                reloaded.getId().toString(),
                                reloaded.getAmount(),
                                reloaded.getTransactionType().name(),
                                reloaded.getTransactionDate(),
                                reloaded.getDescription(),
                                reloaded.getCategory().getName(),
                                reloaded.getCategory().getId().toString(),
                                reloaded.getCategory().getIcon(),
                                reloaded.getCategory().getColor(),
                                reloaded.getAccount().getName(),
                                reloaded.getAccount().getId().toString(),
                                reloaded.getRecordedBy().getDisplayName());
        }

        // ── Private Helpers ─────────────────────────────────────────

        /**
         * Computes the balance delta to UNDO a ledger entry on a specific account.
         * If the account was credited (money left), reversal adds it back (+).
         * If the account was debited (money entered), reversal takes it away (-).
         */
        private BigDecimal computeBalanceDelta(LedgerEntry entry, UUID accountId) {
                if (entry.getCreditAccountId().equals(accountId)) {
                        // Original credited this account (money left) → reversal: money comes back
                        return entry.getAmount();
                } else if (entry.getDebitAccountId().equals(accountId)) {
                        // Original debited this account (money entered) → reversal: money leaves
                        return entry.getAmount().negate();
                }
                return BigDecimal.ZERO;
        }

        /**
         * Computes the balance delta for a NEW transaction on a user account.
         */
        private BigDecimal computeNewBalanceDelta(
                        Transaction.TransactionType txType, UUID debitAccountId,
                        UUID creditAccountId, BigDecimal amount, UUID userAccountId) {
                if (txType == Transaction.TransactionType.EXPENSE) {
                        // Expense: credit = userAccount → money leaves → negative
                        return amount.negate();
                } else {
                        // Income: debit = userAccount → money enters → positive
                        return amount;
                }
        }

        /**
         * Atomically updates a projection with optimistic locking.
         */
        private void updateProjectionAtomically(UUID accountId, BigDecimal delta, UUID householdId) {
                AccountBalanceProjection projection = projectionRepository
                                .findByAccountId(accountId)
                                .orElseGet(() -> {
                                        AccountBalanceProjection p = AccountBalanceProjection.createForAccount(
                                                        accountId, householdId);
                                        return projectionRepository.save(p);
                                });

                entityManager.flush();
                entityManager.detach(projection);

                int updated = projectionRepository.updateBalanceAtomically(
                                accountId, delta, projection.getVersion());

                if (updated == 0) {
                        throw new ObjectOptimisticLockingFailureException(
                                        AccountBalanceProjection.class.getSimpleName(),
                                        projection.getId());
                }

                log.debug("Projection updated: account={}, delta={}", accountId, delta);
        }
}
