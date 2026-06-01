package com.gubee.stock.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.gubee.stock.domain.model.InconsistencyReport;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record InconsistencyResponse(
        List<StockMovementResponse> flaggedMovements,
        List<OrderStateResponse> pendingOrders
) {

    public static InconsistencyResponse from(InconsistencyReport report) {
        return new InconsistencyResponse(
                report.flaggedMovements().stream().map(StockMovementResponse::from).toList(),
                report.pendingOrders().stream().map(OrderStateResponse::from).toList()
        );
    }
}
