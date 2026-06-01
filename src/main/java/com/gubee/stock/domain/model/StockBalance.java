package com.gubee.stock.domain.model;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Aggregate root for the current available stock per (accountId, sku).
 * Pure domain object - no JPA, no Spring. Optimistic locking is enforced
 * by the persistence adapter using {@link #version()}.
 */
public final class StockBalance {

    private final String accountId;
    private final String sku;
    private int availableQuantity;
    private long version;
    private OffsetDateTime updatedAt;

    public StockBalance(String accountId, String sku, int availableQuantity, long version, OffsetDateTime updatedAt) {
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.sku = Objects.requireNonNull(sku, "sku");
        this.availableQuantity = availableQuantity;
        this.version = version;
        this.updatedAt = updatedAt;
    }

    public static StockBalance empty(String accountId, String sku) {
        return new StockBalance(accountId, sku, 0, 0L, OffsetDateTime.now());
    }

    /**
     * Reconciliation context: events may arrive out of order (e.g. sale before
     * the stock sync). A temporarily negative balance is recorded as-is so the
     * audit trail keeps integrity; downstream consumers/UI surface the anomaly.
     */
    public void apply(int delta, OffsetDateTime when) {
        this.availableQuantity = this.availableQuantity + delta;
        this.updatedAt = when;
    }

    public String accountId() {
        return accountId;
    }

    public String sku() {
        return sku;
    }

    public int availableQuantity() {
        return availableQuantity;
    }

    public long version() {
        return version;
    }

    public OffsetDateTime updatedAt() {
        return updatedAt;
    }
}
