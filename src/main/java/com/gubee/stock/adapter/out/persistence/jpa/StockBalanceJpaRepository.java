package com.gubee.stock.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StockBalanceJpaRepository extends JpaRepository<StockBalanceEntity, StockBalanceId> {
}
