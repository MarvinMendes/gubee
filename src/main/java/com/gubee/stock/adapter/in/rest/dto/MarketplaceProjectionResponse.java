package com.gubee.stock.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.gubee.stock.domain.model.MarketplaceStockProjection;
import com.gubee.stock.domain.model.MovementType;

import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MarketplaceProjectionResponse(
        String accountId,
        String sku,
        String marketplace,
        int quantitySynced,
        int masterAvailableQuantity,
        int divergence,
        MovementType lastEventType,
        OffsetDateTime lastEventAt
) {

    public static MarketplaceProjectionResponse from(MarketplaceStockProjection projection, int masterQuantity) {
        return new MarketplaceProjectionResponse(
                projection.accountId(),
                projection.sku(),
                projection.marketplace(),
                projection.quantitySynced(),
                masterQuantity,
                masterQuantity - projection.quantitySynced(),
                projection.lastEventType(),
                projection.lastEventAt()
        );
    }
}
