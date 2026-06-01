package com.gubee.stock.domain.model;

import java.time.OffsetDateTime;

/**
 * Append-only audit record. One row per processed event so the operator can
 * reconstruct how the current balance (or projection) was formed.
 *
 * <p>{@code flags} carries optional, comma-separated markers such as
 * {@code NEGATIVE_BALANCE} or {@code OUT_OF_ORDER} that downstream tooling
 * surfaces as anomalies.
 */
public record StockMovement(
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

    public static StockMovement newRecord(
            String eventId,
            String accountId,
            String sku,
            String marketplace,
            MovementType type,
            int quantityChange,
            int balanceAfter,
            String source,
            String flags,
            OffsetDateTime occurredAt
    ) {
        return new StockMovement(
                null,
                eventId,
                accountId,
                sku,
                marketplace,
                type,
                quantityChange,
                balanceAfter,
                source,
                flags,
                occurredAt,
                OffsetDateTime.now()
        );
    }
}
