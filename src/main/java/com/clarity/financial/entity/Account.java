package com.clarity.financial.entity;

import com.clarity.common.entity.BaseEntity;
import com.clarity.household.entity.Household;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Financial account owned by a household.
 *
 * <p>
 * Account types: CASH, BANK, CREDIT_CARD, E_WALLET.
 * Default currency is IDR. Uses LAZY fetch on household
 * to prevent unnecessary joins in account-list queries.
 * </p>
 */
@Entity
@Table(name = "accounts")
public class Account extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false, updatable = false)
    private Household household;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 20)
    private AccountType accountType;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "IDR";

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    // ── Account Type Enum ───────────────────────────────────

    public enum AccountType {
        CASH, BANK, CREDIT_CARD, E_WALLET, SYSTEM
    }

    // ── Getters & Setters ───────────────────────────────────

    public Household getHousehold() {
        return household;
    }

    public void setHousehold(Household household) {
        this.household = household;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AccountType getAccountType() {
        return accountType;
    }

    public void setAccountType(AccountType accountType) {
        this.accountType = accountType;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
