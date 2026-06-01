package com.gubee.stock.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MarketplaceStockProjectionJpaRepository
        extends JpaRepository<MarketplaceStockProjectionEntity, MarketplaceStockProjectionId> {

    List<MarketplaceStockProjectionEntity> findByIdAccountIdAndIdSku(String accountId, String sku);
}
