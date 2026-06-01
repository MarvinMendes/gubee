package com.gubee.stock.domain.port.in;

import com.gubee.stock.domain.model.StockEvent;

public interface ProcessStockEventUseCase {

    /**
     * Apply the event to the current balance and persist an audit movement.
     * Implementations MUST be idempotent: replaying the same {@code eventId}
     * has no observable effect.
     *
     * @return {@code true} when the event was applied; {@code false} when it
     *         was already processed (duplicate).
     */
    boolean process(StockEvent event);
}
