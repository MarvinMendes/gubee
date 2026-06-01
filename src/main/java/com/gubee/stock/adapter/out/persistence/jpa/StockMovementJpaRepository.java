package com.gubee.stock.adapter.out.persistence.jpa;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StockMovementJpaRepository extends JpaRepository<StockMovementEntity, Long> {

    Page<StockMovementEntity> findByAccountIdAndSkuOrderByOccurredAtDesc(String accountId, String sku, Pageable pageable);
}
