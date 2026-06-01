package com.gubee.stock.adapter.in.rest.dto;

import com.gubee.stock.domain.model.MovementType;
import com.gubee.stock.domain.model.StockMovement;

import java.time.OffsetDateTime;

public record StockMovementResponse(
        Long id,
        String eventId,
        String accountId,
        String sku,
        MovementType type,
        int quantityChange,
        int balanceAfter,
        String source,
        OffsetDateTime occurredAt,
        OffsetDateTime processedAt
) {

    public static StockMovementResponse from(StockMovement movement) {
        return new StockMovementResponse(
                movement.id(),
                movement.eventId(),
                movement.accountId(),
                movement.sku(),
                movement.type(),
                movement.quantityChange(),
                movement.balanceAfter(),
                movement.source(),
                movement.occurredAt(),
                movement.processedAt()
        );
    }
}
