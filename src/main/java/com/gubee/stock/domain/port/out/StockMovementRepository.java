package com.gubee.stock.domain.port.out;

import com.gubee.stock.domain.model.StockMovement;

import java.util.List;

public interface StockMovementRepository {

    StockMovement append(StockMovement movement);

    List<StockMovement> findByAccountAndSku(String accountId, String sku, int page, int size);

    /**
     * Returns movements whose {@code flags} column is non-null - i.e. movements
     * that carry an anomaly marker such as {@code NEGATIVE_BALANCE},
     * {@code OUT_OF_ORDER}, {@code LOGICAL_DUPLICATE} or {@code DEFERRED}.
     * {@code accountId} and {@code sku} are optional filters; pass {@code null}
     * (or blank) to widen the search.
     */
    List<StockMovement> findFlagged(String accountId, String sku, int page, int size);
}
