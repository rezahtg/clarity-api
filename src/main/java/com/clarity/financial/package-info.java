/**
 * Financial domain module – Double-entry ledger, transactions, accounts.
 *
 * <p>
 * Core invariant: {@code ledger_entries} is INSERT-ONLY. Balance changes
 * are always recorded as debit/credit pairs, never as direct mutations.
 * </p>
 */
package com.clarity.financial;
