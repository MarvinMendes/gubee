package com.gubee.stock.domain.port.out;

import com.gubee.stock.domain.model.StockBalance;

import java.util.Optional;

public interface StockBalanceRepository {

    Optional<StockBalance> findByAccountAndSku(String accountId, String sku);

    StockBalance save(StockBalance balance);
}
