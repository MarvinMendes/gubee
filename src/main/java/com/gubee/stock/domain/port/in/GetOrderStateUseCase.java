package com.gubee.stock.domain.port.in;

import com.gubee.stock.domain.model.OrderState;

import java.util.Optional;

public interface GetOrderStateUseCase {

    Optional<OrderState> findOrderState(String marketplace, String accountId, String externalOrderId);
}
