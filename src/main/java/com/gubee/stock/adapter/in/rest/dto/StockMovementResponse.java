package com.gubee.stock.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.gubee.stock.domain.model.MovementType;
import com.gubee.stock.domain.model.StockMovement;

import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record StockMovementResponse(
        Long id,
        String eventId,
        String accountId,
        String sku,
        String marketplace,
        MovementType type,
        int quantityChange,
        int balanceAfter,
        String source,
        String flags,
        OffsetDateTime occurredAt,
        OffsetDateTime processedAt
) {

    public static StockMovementResponse from(StockMovement movement) {
        return new StockMovementResponse(
                movement.id(),
                movement.eventId(),
                movement.accountId(),
                movement.sku(),
                movement.marketplace(),
                movement.type(),
                movement.quantityChange(),
                movement.balanceAfter(),
                movement.source(),
                movement.flags(),
                movement.occurredAt(),
                movement.processedAt()
        );
    }
}
