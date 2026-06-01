package com.gubee.stock.domain.port.in;

import com.gubee.stock.domain.model.InconsistencyReport;

public interface GetInconsistenciesUseCase {

    /**
     * Reads anomalies persisted by the reconciliation pipeline.
     *
     * @param accountId optional account filter (null/blank = all accounts)
     * @param sku       optional SKU filter (null/blank = all SKUs)
     * @param type      {@code "FLAGGED_MOVEMENT"} or {@code "PENDING_ORDER"};
     *                  null/blank returns both.
     * @param page      zero-based page index applied to each list independently
     * @param size      page size applied to each list independently
     */
    InconsistencyReport findInconsistencies(String accountId, String sku, String type, int page, int size);
}
