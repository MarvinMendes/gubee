package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.StockBalance;
import com.gubee.stock.domain.port.out.StockBalanceRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class StockBalanceRepositoryAdapter implements StockBalanceRepository {

    private final StockBalanceJpaRepository jpa;

    public StockBalanceRepositoryAdapter(StockBalanceJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<StockBalance> findByAccountAndSku(String accountId, String sku) {
        return jpa.findById(new StockBalanceId(accountId, sku))
                .map(StockBalanceEntity::toDomain);
    }

    @Override
    public StockBalance save(StockBalance balance) {
        StockBalanceId id = new StockBalanceId(balance.accountId(), balance.sku());
        StockBalanceEntity entity = jpa.findById(id).orElseGet(() -> StockBalanceEntity.fromDomain(balance));
        entity.setAvailableQuantity(balance.availableQuantity());
        entity.setUpdatedAt(balance.updatedAt());
        StockBalanceEntity saved = jpa.save(entity);
        return saved.toDomain();
    }
}
