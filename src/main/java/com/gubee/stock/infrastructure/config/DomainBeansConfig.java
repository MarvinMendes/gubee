package com.gubee.stock.infrastructure.config;

import com.gubee.stock.domain.port.out.MarketplaceStockProjectionRepository;
import com.gubee.stock.domain.port.out.OrderStateRepository;
import com.gubee.stock.domain.port.out.ProcessedEventRepository;
import com.gubee.stock.domain.port.out.StockBalanceRepository;
import com.gubee.stock.domain.port.out.StockMovementRepository;
import com.gubee.stock.domain.service.StockReconciliationService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the pure-domain service into the Spring context.
 * Keeps the domain free from framework annotations.
 */
@Configuration
public class DomainBeansConfig {

    @Bean
    StockReconciliationService stockReconciliationService(
            StockBalanceRepository balanceRepository,
            StockMovementRepository movementRepository,
            ProcessedEventRepository processedEventRepository,
            OrderStateRepository orderStateRepository,
            MarketplaceStockProjectionRepository projectionRepository) {
        return new StockReconciliationService(
                balanceRepository,
                movementRepository,
                processedEventRepository,
                orderStateRepository,
                projectionRepository);
    }
}
