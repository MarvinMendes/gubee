package com.gubee.stock.domain.model;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Mirror of the marketplace's expected stock for a given
 * {@code (accountId, sku, marketplace)}. Updated by {@code STOCK_SYNC_SENT}
 * (absolute set) and is the basis for divergence reports against the master
 * {@link StockBalance}.
 *
 * <p>{@code MARKETPLACE_STOCK_RESTORED} is recorded for audit but does not
 * mutate this projection: it represents the marketplace's own internal
 * recomposition and is reconciled by the next {@code STOCK_SYNC_SENT} we
 * issue.
 */
public final class MarketplaceStockProjection {

    private final String accountId;
    private final String sku;
    private final String marketplace;
    private int quantitySynced;
    private MovementType lastEventType;
    private OffsetDateTime lastEventAt;
    private long version;

    public MarketplaceStockProjection(String accountId,
                                      String sku,
                                      String marketplace,
                                      int quantitySynced,
                                      MovementType lastEventType,
                                      OffsetDateTime lastEventAt,
                                      long version) {
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.sku = Objects.requireNonNull(sku, "sku");
        this.marketplace = Objects.requireNonNull(marketplace, "marketplace");
        this.quantitySynced = quantitySynced;
        this.lastEventType = lastEventType;
        this.lastEventAt = lastEventAt;
        this.version = version;
    }

    public static MarketplaceStockProjection empty(String accountId, String sku, String marketplace) {
        return new MarketplaceStockProjection(accountId, sku, marketplace, 0, null, null, 0L);
    }

    public void applySync(int quantitySent, OffsetDateTime when) {
        this.quantitySynced = quantitySent;
        this.lastEventType = MovementType.STOCK_SYNC_SENT;
        this.lastEventAt = when;
    }

    public void registerRestore(OffsetDateTime when) {
        this.lastEventType = MovementType.MARKETPLACE_STOCK_RESTORED;
        this.lastEventAt = when;
    }

    public String accountId() {
        return accountId;
    }

    public String sku() {
        return sku;
    }

    public String marketplace() {
        return marketplace;
    }

    public int quantitySynced() {
        return quantitySynced;
    }

    public MovementType lastEventType() {
        return lastEventType;
    }

    public OffsetDateTime lastEventAt() {
        return lastEventAt;
    }

    public long version() {
        return version;
    }
}
