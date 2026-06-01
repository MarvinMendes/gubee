package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.StockMovement;
import com.gubee.stock.domain.port.out.StockMovementRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class StockMovementRepositoryAdapter implements StockMovementRepository {

    private final StockMovementJpaRepository jpa;

    public StockMovementRepositoryAdapter(StockMovementJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public StockMovement append(StockMovement movement) {
        StockMovementEntity entity = StockMovementEntity.fromDomain(movement);
        return jpa.save(entity).toDomain();
    }

    @Override
    public List<StockMovement> findByAccountAndSku(String accountId, String sku, int page, int size) {
        return jpa.findByAccountIdAndSkuOrderByOccurredAtDesc(accountId, sku, PageRequest.of(page, size))
                .map(StockMovementEntity::toDomain)
                .getContent();
    }
}
