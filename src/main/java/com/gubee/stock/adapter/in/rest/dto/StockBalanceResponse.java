package com.gubee.stock.adapter.in.rest.dto;

import com.gubee.stock.domain.model.StockBalance;

import java.time.OffsetDateTime;

public record StockBalanceResponse(
        String accountId,
        String sku,
        int availableQuantity,
        long version,
        OffsetDateTime updatedAt
) {

    public static StockBalanceResponse from(StockBalance balance) {
        return new StockBalanceResponse(
                balance.accountId(),
                balance.sku(),
                balance.availableQuantity(),
                balance.version(),
                balance.updatedAt()
        );
    }
}
