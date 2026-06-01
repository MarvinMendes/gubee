package com.gubee.stock.domain.model;

import java.time.OffsetDateTime;

/**
 * Sealed hierarchy of inbound stock-impacting events.
 * Only {@link OrderCreated} is materialized for now; new events
 * are introduced by adding new permitted subtypes here, forcing
 * the domain service to handle them exhaustively (pattern matching).
 */
public sealed interface StockEvent permits StockEvent.OrderCreated {

    String eventId();

    String accountId();

    String sku();

    OffsetDateTime occurredAt();

    String source();

    record OrderCreated(
            String eventId,
            String accountId,
            String sku,
            int quantity,
            String externalOrderId,
            String marketplace,
            OffsetDateTime occurredAt
    ) implements StockEvent {

        @Override
        public String source() {
            return marketplace;
        }
    }
}
