package com.gubee.stock.domain.model;

import java.time.OffsetDateTime;

/**
 * Append-only audit record. Each processed event yields one StockMovement so the
 * caller can explain how the current balance was formed.
 */
public record StockMovement(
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

    public static StockMovement newRecord(
            String eventId,
            String accountId,
            String sku,
            MovementType type,
            int quantityChange,
            int balanceAfter,
            String source,
            OffsetDateTime occurredAt
    ) {
        return new StockMovement(
                null,
                eventId,
                accountId,
                sku,
                type,
                quantityChange,
                balanceAfter,
                source,
                occurredAt,
                OffsetDateTime.now()
        );
    }
}
