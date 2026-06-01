package com.gubee.stock.domain.service;

import com.gubee.stock.domain.model.MovementType;
import com.gubee.stock.domain.model.StockBalance;
import com.gubee.stock.domain.model.StockEvent;
import com.gubee.stock.domain.model.StockMovement;
import com.gubee.stock.domain.port.in.GetAuditTrailUseCase;
import com.gubee.stock.domain.port.in.ProcessStockEventUseCase;
import com.gubee.stock.domain.port.in.QueryStockUseCase;
import com.gubee.stock.domain.port.out.ProcessedEventRepository;
import com.gubee.stock.domain.port.out.StockBalanceRepository;
import com.gubee.stock.domain.port.out.StockMovementRepository;

import java.util.List;
import java.util.Optional;

/**
 * Pure domain service. Has no Spring or persistence annotations: the
 * Spring bean is declared in {@code com.gubee.stock.infrastructure.config.DomainBeansConfig}.
 *
 * <p>Concurrency &amp; ordering:
 * <ul>
 *   <li>Idempotency is guaranteed by {@link ProcessedEventRepository#markIfAbsent(String)}
 *       called <em>before</em> any state mutation. The repository implementation MUST run
 *       inside the same database transaction as the balance/movement writes, so a duplicate
 *       insert violates the PK and aborts the whole unit.</li>
 *   <li>In-key ordering is guaranteed upstream by the Kafka producer partitioning on
 *       {@code accountId|sku}. Optimistic locking on the balance protects against
 *       accidental cross-partition races.</li>
 * </ul>
 */
public class StockReconciliationService implements ProcessStockEventUseCase, QueryStockUseCase, GetAuditTrailUseCase {

    private final StockBalanceRepository balanceRepository;
    private final StockMovementRepository movementRepository;
    private final ProcessedEventRepository processedEventRepository;

    public StockReconciliationService(StockBalanceRepository balanceRepository,
                                      StockMovementRepository movementRepository,
                                      ProcessedEventRepository processedEventRepository) {
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
        this.processedEventRepository = processedEventRepository;
    }

    @Override
    public boolean process(StockEvent event) {
        if (!processedEventRepository.markIfAbsent(event.eventId())) {
            return false;
        }

        if (event instanceof StockEvent.OrderCreated orderCreated) {
            int delta = -orderCreated.quantity();
            applyDelta(event, delta, MovementType.ORDER_CREATED);
            return true;
        }
        throw new IllegalStateException("Unsupported event type: " + event.getClass().getSimpleName());
    }

    private void applyDelta(StockEvent event, int delta, MovementType type) {
        StockBalance balance = balanceRepository
                .findByAccountAndSku(event.accountId(), event.sku())
                .orElseGet(() -> StockBalance.empty(event.accountId(), event.sku()));

        balance.apply(delta, event.occurredAt());
        StockBalance saved = balanceRepository.save(balance);

        StockMovement movement = StockMovement.newRecord(
                event.eventId(),
                event.accountId(),
                event.sku(),
                type,
                delta,
                saved.availableQuantity(),
                event.source(),
                event.occurredAt()
        );
        movementRepository.append(movement);
    }

    @Override
    public Optional<StockBalance> findBalance(String accountId, String sku) {
        return balanceRepository.findByAccountAndSku(accountId, sku);
    }

    @Override
    public List<StockMovement> findMovements(String accountId, String sku, int page, int size) {
        return movementRepository.findByAccountAndSku(accountId, sku, page, size);
    }
}
