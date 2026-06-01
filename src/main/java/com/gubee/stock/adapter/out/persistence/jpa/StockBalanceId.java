package com.gubee.stock.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class StockBalanceId implements Serializable {

    @Column(name = "account_id", nullable = false, length = 64)
    private String accountId;

    @Column(name = "sku", nullable = false, length = 128)
    private String sku;

    protected StockBalanceId() {
    }

    public StockBalanceId(String accountId, String sku) {
        this.accountId = accountId;
        this.sku = sku;
    }

    public String getAccountId() {
        return accountId;
    }

    public String getSku() {
        return sku;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof StockBalanceId that)) return false;
        return Objects.equals(accountId, that.accountId) && Objects.equals(sku, that.sku);
    }

    @Override
    public int hashCode() {
        return Objects.hash(accountId, sku);
    }
}
