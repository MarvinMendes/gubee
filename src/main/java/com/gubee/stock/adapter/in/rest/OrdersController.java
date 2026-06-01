package com.gubee.stock.adapter.in.rest;

import com.gubee.stock.adapter.in.rest.dto.OrderStateResponse;
import com.gubee.stock.domain.port.in.GetOrderStateUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/orders")
@Tag(name = "Orders", description = "Per-order state and history for reconciliation")
public class OrdersController {

    private final GetOrderStateUseCase getOrderStateUseCase;

    public OrdersController(GetOrderStateUseCase getOrderStateUseCase) {
        this.getOrderStateUseCase = getOrderStateUseCase;
    }

    @Operation(summary = "Current state of an order in the reconciliation pipeline")
    @GetMapping("/{marketplace}/{accountId}/{externalOrderId}")
    public ResponseEntity<OrderStateResponse> getOrderState(
            @PathVariable String marketplace,
            @PathVariable String accountId,
            @PathVariable String externalOrderId) {
        return getOrderStateUseCase.findOrderState(marketplace, accountId, externalOrderId)
                .map(OrderStateResponse::from)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Order state not found"));
    }
}
