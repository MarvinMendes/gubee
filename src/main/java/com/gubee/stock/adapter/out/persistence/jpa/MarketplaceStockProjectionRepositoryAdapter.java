package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.MarketplaceStockProjection;
import com.gubee.stock.domain.port.out.MarketplaceStockProjectionRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class MarketplaceStockProjectionRepositoryAdapter implements MarketplaceStockProjectionRepository {

    private final MarketplaceStockProjectionJpaRepository jpa;

    public MarketplaceStockProjectionRepositoryAdapter(MarketplaceStockProjectionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<MarketplaceStockProjection> findByKey(String accountId, String sku, String marketplace) {
        return jpa.findById(new MarketplaceStockProjectionId(accountId, sku, marketplace))
                .map(MarketplaceStockProjectionEntity::toDomain);
    }

    @Override
    public List<MarketplaceStockProjection> findAllByAccountAndSku(String accountId, String sku) {
        return jpa.findByIdAccountIdAndIdSku(accountId, sku).stream()
                .map(MarketplaceStockProjectionEntity::toDomain)
                .toList();
    }

    @Override
    public MarketplaceStockProjection save(MarketplaceStockProjection projection) {
        MarketplaceStockProjectionId id = new MarketplaceStockProjectionId(
                projection.accountId(), projection.sku(), projection.marketplace());
        MarketplaceStockProjectionEntity entity = jpa.findById(id)
                .orElseGet(() -> MarketplaceStockProjectionEntity.fromDomain(projection));
        entity.applyFromDomain(projection);
        return jpa.save(entity).toDomain();
    }
}
