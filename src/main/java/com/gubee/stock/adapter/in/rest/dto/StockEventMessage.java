package com.gubee.stock.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.gubee.stock.domain.model.StockEvent;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

/**
 * Sealed transport hierarchy shared by the REST adapter and the Kafka
 * serializer. The {@code type} discriminator drives Jackson polymorphic
 * deserialization, so each subtype carries only the fields the wire payload
 * defines and validates them independently.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXISTING_PROPERTY, property = "type", visible = true)
@JsonSubTypes({
        @JsonSubTypes.Type(value = StockEventMessage.OrderCreated.class, name = "ORDER_CREATED"),
        @JsonSubTypes.Type(value = StockEventMessage.OrderCancelled.class, name = "ORDER_CANCELLED"),
        @JsonSubTypes.Type(value = StockEventMessage.StockAdjusted.class, name = "STOCK_ADJUSTED"),
        @JsonSubTypes.Type(value = StockEventMessage.StockSyncSent.class, name = "STOCK_SYNC_SENT"),
        @JsonSubTypes.Type(value = StockEventMessage.MarketplaceStockRestored.class, name = "MARKETPLACE_STOCK_RESTORED")
})
public sealed interface StockEventMessage permits
        StockEventMessage.OrderCreated,
        StockEventMessage.OrderCancelled,
        StockEventMessage.StockAdjusted,
        StockEventMessage.StockSyncSent,
        StockEventMessage.MarketplaceStockRestored {

    String eventId();

    EventType type();

    OffsetDateTime occurredAt();

    String accountId();

    String sku();

    StockEvent toDomain();

    enum EventType {
        ORDER_CREATED,
        ORDER_CANCELLED,
        STOCK_ADJUSTED,
        STOCK_SYNC_SENT,
        MARKETPLACE_STOCK_RESTORED
    }

    record OrderCreated(
            @NotBlank String eventId,
            @NotNull EventType type,
            @NotNull OffsetDateTime occurredAt,
            @NotBlank String marketplace,
            @NotBlank String accountId,
            @NotBlank String externalOrderId,
            @NotBlank String sku,
            @NotNull @Min(1) Integer quantity
    ) implements StockEventMessage {

        @Override
        public StockEvent toDomain() {
            return new StockEvent.OrderCreated(eventId, accountId, sku, quantity, externalOrderId, marketplace, occurredAt);
        }
    }

    record OrderCancelled(
            @NotBlank String eventId,
            @NotNull EventType type,
            @NotNull OffsetDateTime occurredAt,
            @NotBlank String marketplace,
            @NotBlank String accountId,
            @NotBlank String externalOrderId,
            @NotBlank String sku,
            @NotNull @Min(1) Integer quantity
    ) implements StockEventMessage {

        @Override
        public StockEvent toDomain() {
            return new StockEvent.OrderCancelled(eventId, accountId, sku, quantity, externalOrderId, marketplace, occurredAt);
        }
    }

    record StockAdjusted(
            @NotBlank String eventId,
            @NotNull EventType type,
            @NotNull OffsetDateTime occurredAt,
            @NotBlank String accountId,
            @NotBlank String sku,
            @NotNull @Min(0) Integer available,
            String reason
    ) implements StockEventMessage {

        @Override
        public StockEvent toDomain() {
            return new StockEvent.StockAdjusted(eventId, accountId, sku, available, reason, occurredAt);
        }
    }

    record StockSyncSent(
            @NotBlank String eventId,
            @NotNull EventType type,
            @NotNull OffsetDateTime occurredAt,
            @NotBlank String marketplace,
            @NotBlank String accountId,
            @NotBlank String sku,
            @NotNull @Min(0) Integer quantitySent
    ) implements StockEventMessage {

        @Override
        public StockEvent toDomain() {
            return new StockEvent.StockSyncSent(eventId, accountId, sku, quantitySent, marketplace, occurredAt);
        }
    }

    record MarketplaceStockRestored(
            @NotBlank String eventId,
            @NotNull EventType type,
            @NotNull OffsetDateTime occurredAt,
            @NotBlank String marketplace,
            @NotBlank String accountId,
            @NotBlank String externalOrderId,
            @NotBlank String sku,
            @NotNull @Min(1) Integer quantity
    ) implements StockEventMessage {

        @Override
        public StockEvent toDomain() {
            return new StockEvent.MarketplaceStockRestored(eventId, accountId, sku, quantity, externalOrderId, marketplace, occurredAt);
        }
    }
}
