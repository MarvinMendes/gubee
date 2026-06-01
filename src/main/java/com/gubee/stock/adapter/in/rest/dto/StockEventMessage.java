package com.gubee.stock.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.gubee.stock.domain.model.StockEvent;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

/**
 * Transport DTO used both by the REST adapter and the Kafka serializer.
 * Tagged by {@link EventType}; new event types add a new enum value and a new
 * branch in {@link #toDomain()}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StockEventMessage(
        @NotBlank String eventId,
        @NotNull EventType type,
        @NotNull OffsetDateTime occurredAt,
        String marketplace,
        @NotBlank String accountId,
        String externalOrderId,
        @NotBlank String sku,
        @NotNull @Min(1) Integer quantity
) {

    public enum EventType {
        ORDER_CREATED
    }

    public StockEvent toDomain() {
        return switch (type) {
            case ORDER_CREATED -> new StockEvent.OrderCreated(
                    eventId,
                    accountId,
                    sku,
                    quantity,
                    externalOrderId,
                    marketplace,
                    occurredAt
            );
        };
    }
}
