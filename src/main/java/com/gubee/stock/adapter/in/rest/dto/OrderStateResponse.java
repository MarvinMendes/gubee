package com.gubee.stock.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.gubee.stock.domain.model.OrderState;

import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrderStateResponse(
        String marketplace,
        String accountId,
        String externalOrderId,
        String sku,
        int quantity,
        OrderState.Status status,
        int pendingQuantity,
        OffsetDateTime updatedAt
) {

    public static OrderStateResponse from(OrderState state) {
        return new OrderStateResponse(
                state.marketplace(),
                state.accountId(),
                state.externalOrderId(),
                state.sku(),
                state.quantity(),
                state.status(),
                state.pendingQuantity(),
                state.updatedAt()
        );
    }
}
