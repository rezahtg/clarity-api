package com.clarity.household.entity;

import com.clarity.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A household represents a couple/family unit.
 *
 * <p>
 * All financial data in Clarity is scoped to a household. The household
 * is the top-level multi-tenancy boundary – users, accounts, transactions,
 * and projections all belong to exactly one household.
 * </p>
 */
@Entity
@Table(name = "households")
public class Household extends BaseEntity {

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "default_currency", nullable = false, length = 3)
    private String defaultCurrency = "IDR";

    @Column(name = "timezone", nullable = false, length = 50)
    private String timezone = "Asia/Jakarta";

    // ── Getters & Setters ───────────────────────────────────

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDefaultCurrency() {
        return defaultCurrency;
    }

    public void setDefaultCurrency(String defaultCurrency) {
        this.defaultCurrency = defaultCurrency;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }
}
