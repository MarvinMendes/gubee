package com.gubee.stock.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class MarketplaceStockProjectionId implements Serializable {

    @Column(name = "account_id", nullable = false, length = 64)
    private String accountId;

    @Column(name = "sku", nullable = false, length = 128)
    private String sku;

    @Column(name = "marketplace", nullable = false, length = 64)
    private String marketplace;

    protected MarketplaceStockProjectionId() {
    }

    public MarketplaceStockProjectionId(String accountId, String sku, String marketplace) {
        this.accountId = accountId;
        this.sku = sku;
        this.marketplace = marketplace;
    }

    public String getAccountId() {
        return accountId;
    }

    public String getSku() {
        return sku;
    }

    public String getMarketplace() {
        return marketplace;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MarketplaceStockProjectionId that)) return false;
        return Objects.equals(accountId, that.accountId)
                && Objects.equals(sku, that.sku)
                && Objects.equals(marketplace, that.marketplace);
    }

    @Override
    public int hashCode() {
        return Objects.hash(accountId, sku, marketplace);
    }
}
