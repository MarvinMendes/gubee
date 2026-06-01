package com.gubee.stock.domain.port.in;

import com.gubee.stock.domain.model.MarketplaceStockProjection;

import java.util.List;

public interface GetMarketplaceProjectionUseCase {

    List<MarketplaceStockProjection> findProjections(String accountId, String sku);
}
