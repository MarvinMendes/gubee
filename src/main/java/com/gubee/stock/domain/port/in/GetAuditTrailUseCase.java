package com.gubee.stock.domain.port.in;

import com.gubee.stock.domain.model.StockMovement;

import java.util.List;

public interface GetAuditTrailUseCase {

    List<StockMovement> findMovements(String accountId, String sku, int page, int size);
}
