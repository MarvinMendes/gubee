package com.gubee.stock.domain.port.out;

import com.gubee.stock.domain.model.MarketplaceStockProjection;

import java.util.List;
import java.util.Optional;

public interface MarketplaceStockProjectionRepository {

    Optional<MarketplaceStockProjection> findByKey(String accountId, String sku, String marketplace);

    List<MarketplaceStockProjection> findAllByAccountAndSku(String accountId, String sku);

    MarketplaceStockProjection save(MarketplaceStockProjection projection);
}
