package com.gubee.stock.adapter.out.persistence.jpa;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface StockMovementJpaRepository extends JpaRepository<StockMovementEntity, Long> {

    Page<StockMovementEntity> findByAccountIdAndSkuOrderByOccurredAtDesc(String accountId, String sku, Pageable pageable);

    @Query("""
            SELECT m FROM StockMovementEntity m
            WHERE m.flags IS NOT NULL
              AND (:accountId IS NULL OR m.accountId = :accountId)
              AND (:sku IS NULL OR m.sku = :sku)
            ORDER BY m.occurredAt DESC
            """)
    Page<StockMovementEntity> findFlagged(@Param("accountId") String accountId,
                                          @Param("sku") String sku,
                                          Pageable pageable);
}
