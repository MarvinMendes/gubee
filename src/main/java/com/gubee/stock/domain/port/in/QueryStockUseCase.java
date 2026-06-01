package com.gubee.stock.domain.port.in;

import com.gubee.stock.domain.model.StockBalance;

import java.util.Optional;

public interface QueryStockUseCase {

    Optional<StockBalance> findBalance(String accountId, String sku);
}
