package com.gubee.stock.domain.port.out;

import com.gubee.stock.domain.model.OrderState;

import java.util.Optional;

public interface OrderStateRepository {

    /**
     * Acquire a pessimistic lock on the order row (or return empty if it does
     * not exist yet). The caller is responsible for issuing this call inside
     * an open transaction; the lock is released on commit/rollback.
     */
    Optional<OrderState> findForUpdate(String marketplace, String accountId, String externalOrderId);

    /**
     * Non-locking read of the current order state - intended for query
     * endpoints that must not block writers.
     */
    Optional<OrderState> findByKey(String marketplace, String accountId, String externalOrderId);

    /**
     * Returns orders currently in {@link OrderState.Status#PENDING_CANCEL}
     * (cancel arrived before create, awaiting the matching CREATE).
     * {@code accountId}/{@code sku} are optional filters.
     */
    java.util.List<OrderState> findPending(String accountId, String sku, int page, int size);

    OrderState save(OrderState orderState);
}
