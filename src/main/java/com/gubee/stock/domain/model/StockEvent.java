package com.gubee.stock.domain.model;

import java.time.OffsetDateTime;

/**
 * Sealed hierarchy of inbound stock-impacting events. Each subtype maps 1:1
 * to a JSON payload accepted by {@code POST /events}.
 *
 * <p>Adding a new event type requires:
 * <ol>
 *   <li>a new {@code permits} entry here,</li>
 *   <li>a new {@code @JsonSubTypes.Type} mapping in the REST DTO,</li>
 *   <li>a new branch in {@code StockReconciliationService}.</li>
 * </ol>
 */
public sealed interface StockEvent permits
        StockEvent.OrderCreated,
        StockEvent.OrderCancelled,
        StockEvent.StockAdjusted,
        StockEvent.StockSyncSent,
        StockEvent.MarketplaceStockRestored {

    String eventId();

    String accountId();

    String sku();

    OffsetDateTime occurredAt();

    /**
     * Free-form origin tag persisted into {@code stock_movement.source}.
     * Marketplace name for marketplace events, {@code reason} for manual
     * adjustments. May be {@code null}.
     */
    String source();

    /**
     * Marketplace this event targets, or {@code null} when the event is
     * marketplace-agnostic (e.g. manual {@link StockAdjusted}).
     */
    String marketplace();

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

    record OrderCancelled(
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

    record StockAdjusted(
            String eventId,
            String accountId,
            String sku,
            int available,
            String reason,
            OffsetDateTime occurredAt
    ) implements StockEvent {

        @Override
        public String source() {
            return reason;
        }

        @Override
        public String marketplace() {
            return null;
        }
    }

    record StockSyncSent(
            String eventId,
            String accountId,
            String sku,
            int quantitySent,
            String marketplace,
            OffsetDateTime occurredAt
    ) implements StockEvent {

        @Override
        public String source() {
            return marketplace;
        }
    }

    record MarketplaceStockRestored(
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
