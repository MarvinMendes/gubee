package com.gubee.stock.domain.port.out;

import com.gubee.stock.domain.model.StockMovement;

import java.util.List;

public interface StockMovementRepository {

    StockMovement append(StockMovement movement);

    List<StockMovement> findByAccountAndSku(String accountId, String sku, int page, int size);
}
