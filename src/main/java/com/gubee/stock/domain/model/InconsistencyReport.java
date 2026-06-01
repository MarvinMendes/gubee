package com.gubee.stock.domain.model;

import java.util.List;

/**
 * Aggregated view of operational anomalies surfaced by the reconciliation
 * pipeline. {@code flaggedMovements} are entries in {@code stock_movement}
 * whose {@code flags} column is non-null (e.g. {@code NEGATIVE_BALANCE},
 * {@code OUT_OF_ORDER}, {@code LOGICAL_DUPLICATE}, {@code DEFERRED}), and
 * {@code pendingOrders} are {@link OrderState} rows still in
 * {@link OrderState.Status#PENDING_CANCEL}.
 */
public record InconsistencyReport(
        List<StockMovement> flaggedMovements,
        List<OrderState> pendingOrders
) {
}
