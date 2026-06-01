package com.gubee.stock.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class OrderStateId implements Serializable {

    @Column(name = "marketplace", nullable = false, length = 64)
    private String marketplace;

    @Column(name = "account_id", nullable = false, length = 64)
    private String accountId;

    @Column(name = "external_order_id", nullable = false, length = 128)
    private String externalOrderId;

    protected OrderStateId() {
    }

    public OrderStateId(String marketplace, String accountId, String externalOrderId) {
        this.marketplace = marketplace;
        this.accountId = accountId;
        this.externalOrderId = externalOrderId;
    }

    public String getMarketplace() {
        return marketplace;
    }

    public String getAccountId() {
        return accountId;
    }

    public String getExternalOrderId() {
        return externalOrderId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OrderStateId that)) return false;
        return Objects.equals(marketplace, that.marketplace)
                && Objects.equals(accountId, that.accountId)
                && Objects.equals(externalOrderId, that.externalOrderId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(marketplace, accountId, externalOrderId);
    }
}
