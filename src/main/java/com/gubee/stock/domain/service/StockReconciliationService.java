package com.gubee.stock.domain.service;

import com.gubee.stock.domain.model.InconsistencyReport;
import com.gubee.stock.domain.model.MarketplaceStockProjection;
import com.gubee.stock.domain.model.MovementType;
import com.gubee.stock.domain.model.OrderState;
import com.gubee.stock.domain.model.StockBalance;
import com.gubee.stock.domain.model.StockEvent;
import com.gubee.stock.domain.model.StockMovement;
import com.gubee.stock.domain.port.in.GetAuditTrailUseCase;
import com.gubee.stock.domain.port.in.GetInconsistenciesUseCase;
import com.gubee.stock.domain.port.in.GetMarketplaceProjectionUseCase;
import com.gubee.stock.domain.port.in.GetOrderStateUseCase;
import com.gubee.stock.domain.port.in.ProcessStockEventUseCase;
import com.gubee.stock.domain.port.in.QueryStockUseCase;
import com.gubee.stock.domain.port.out.MarketplaceStockProjectionRepository;
import com.gubee.stock.domain.port.out.OrderStateRepository;
import com.gubee.stock.domain.port.out.ProcessedEventRepository;
import com.gubee.stock.domain.port.out.StockBalanceRepository;
import com.gubee.stock.domain.port.out.StockMovementRepository;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure domain service - no Spring, no JPA. The Spring bean is declared in
 * {@code com.gubee.stock.infrastructure.config.DomainBeansConfig}.
 *
 * <p>Per the architecture decision (DECISIONS.md), the master
 * {@link StockBalance} keyed by {@code (accountId, sku)} is the single
 * source of truth for the seller's real stock. The per-marketplace
 * {@link MarketplaceStockProjection} keyed by
 * {@code (accountId, sku, marketplace)} mirrors what the marketplace
 * should have and is reconciled against the master.
 *
 * <p>Rules implemented here:
 * <ul>
 *   <li>5.1 Idempotency: {@link ProcessedEventRepository#markIfAbsent(String)}
 *       runs first under the same transaction, so duplicate {@code eventId}s
 *       are skipped without side effects.</li>
 *   <li>5.2 Logical duplicates: detected via the per-order state machine
 *       ({@link OrderState}) and audited as
 *       {@link MovementType#LOGICAL_DUPLICATE}.</li>
 *   <li>5.3 Out-of-order: an {@code ORDER_CANCELLED} without prior
 *       {@code ORDER_CREATED} parks the operation as
 *       {@link OrderState.Status#PENDING_CANCEL}; when the matching
 *       {@code ORDER_CREATED} eventually arrives, both effects are applied
 *       atomically with a {@link MovementType#DEFERRED_COMPENSATION}
 *       movement closing the loop.</li>
 *   <li>5.4 Concurrency: optimistic locking on
 *       {@link StockBalance}/{@link MarketplaceStockProjection} plus
 *       pessimistic locking on {@link OrderState} during transitions.
 *       Negative balances are allowed but flagged as
 *       {@code NEGATIVE_BALANCE} so they surface in observability.</li>
 * </ul>
 */
public class StockReconciliationService implements
        ProcessStockEventUseCase,
        QueryStockUseCase,
        GetAuditTrailUseCase,
        GetMarketplaceProjectionUseCase,
        GetOrderStateUseCase,
        GetInconsistenciesUseCase {

    public static final String TYPE_FLAGGED_MOVEMENT = "FLAGGED_MOVEMENT";
    public static final String TYPE_PENDING_ORDER = "PENDING_ORDER";

    private static final String FLAG_NEGATIVE_BALANCE = "NEGATIVE_BALANCE";
    private static final String FLAG_OUT_OF_ORDER = "OUT_OF_ORDER";
    private static final String FLAG_DEFERRED = "DEFERRED";
    private static final String FLAG_LOGICAL_DUPLICATE = "LOGICAL_DUPLICATE";

    private final StockBalanceRepository balanceRepository;
    private final StockMovementRepository movementRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final OrderStateRepository orderStateRepository;
    private final MarketplaceStockProjectionRepository projectionRepository;

    public StockReconciliationService(StockBalanceRepository balanceRepository,
                                      StockMovementRepository movementRepository,
                                      ProcessedEventRepository processedEventRepository,
                                      OrderStateRepository orderStateRepository,
                                      MarketplaceStockProjectionRepository projectionRepository) {
        this.balanceRepository = Objects.requireNonNull(balanceRepository);
        this.movementRepository = Objects.requireNonNull(movementRepository);
        this.processedEventRepository = Objects.requireNonNull(processedEventRepository);
        this.orderStateRepository = Objects.requireNonNull(orderStateRepository);
        this.projectionRepository = Objects.requireNonNull(projectionRepository);
    }

    @Override
    public boolean process(StockEvent event) {
        if (!processedEventRepository.markIfAbsent(event.eventId())) {
            return false;
        }

        if (event instanceof StockEvent.OrderCreated created) {
            handleOrderCreated(created);
        } else if (event instanceof StockEvent.OrderCancelled cancelled) {
            handleOrderCancelled(cancelled);
        } else if (event instanceof StockEvent.StockAdjusted adjusted) {
            handleStockAdjusted(adjusted);
        } else if (event instanceof StockEvent.StockSyncSent sync) {
            handleStockSyncSent(sync);
        } else if (event instanceof StockEvent.MarketplaceStockRestored restored) {
            handleMarketplaceStockRestored(restored);
        } else {
            throw new IllegalStateException("Unsupported event type: " + event.getClass().getSimpleName());
        }
        return true;
    }

    private void handleOrderCreated(StockEvent.OrderCreated event) {
        Optional<OrderState> existing = orderStateRepository.findForUpdate(
                event.marketplace(), event.accountId(), event.externalOrderId());

        if (existing.isEmpty()) {
            OrderState created = OrderState.created(
                    event.marketplace(), event.accountId(), event.externalOrderId(),
                    event.sku(), event.quantity(), event.occurredAt());
            orderStateRepository.save(created);
            applyDeltaToMaster(event, -event.quantity(), MovementType.ORDER_CREATED, null);
            return;
        }

        OrderState state = existing.get();
        switch (state.status()) {
            case PENDING_CANCEL -> applyDeferredCompensation(event, state);
            case CREATED, CANCELLED -> recordLogicalDuplicate(event, MovementType.ORDER_CREATED);
        }
    }

    private void handleOrderCancelled(StockEvent.OrderCancelled event) {
        Optional<OrderState> existing = orderStateRepository.findForUpdate(
                event.marketplace(), event.accountId(), event.externalOrderId());

        if (existing.isEmpty()) {
            OrderState pending = OrderState.pendingCancel(
                    event.marketplace(), event.accountId(), event.externalOrderId(),
                    event.sku(), event.quantity(), event.occurredAt());
            orderStateRepository.save(pending);

            int currentBalance = currentMasterQuantity(event.accountId(), event.sku());
            StockMovement movement = StockMovement.newRecord(
                    event.eventId(),
                    event.accountId(),
                    event.sku(),
                    event.marketplace(),
                    MovementType.PENDING_CANCEL_DEFERRED,
                    0,
                    currentBalance,
                    event.source(),
                    FLAG_OUT_OF_ORDER,
                    event.occurredAt());
            movementRepository.append(movement);
            return;
        }

        OrderState state = existing.get();
        switch (state.status()) {
            case CREATED -> {
                state.transitionToCancelled(event.occurredAt());
                orderStateRepository.save(state);
                applyDeltaToMaster(event, event.quantity(), MovementType.ORDER_CANCELLED, null);
            }
            case CANCELLED, PENDING_CANCEL -> recordLogicalDuplicate(event, MovementType.ORDER_CANCELLED);
        }
    }

    private void handleStockAdjusted(StockEvent.StockAdjusted event) {
        StockBalance balance = balanceRepository
                .findByAccountAndSku(event.accountId(), event.sku())
                .orElseGet(() -> StockBalance.empty(event.accountId(), event.sku()));

        int previous = balance.availableQuantity();
        int delta = event.available() - previous;
        balance.setAbsolute(event.available(), event.occurredAt());
        StockBalance saved = balanceRepository.save(balance);

        StockMovement movement = StockMovement.newRecord(
                event.eventId(),
                event.accountId(),
                event.sku(),
                null,
                MovementType.STOCK_ADJUSTED_SET,
                delta,
                saved.availableQuantity(),
                event.source(),
                saved.isNegative() ? FLAG_NEGATIVE_BALANCE : null,
                event.occurredAt());
        movementRepository.append(movement);
    }

    private void handleStockSyncSent(StockEvent.StockSyncSent event) {
        MarketplaceStockProjection projection = projectionRepository
                .findByKey(event.accountId(), event.sku(), event.marketplace())
                .orElseGet(() -> MarketplaceStockProjection.empty(event.accountId(), event.sku(), event.marketplace()));

        projection.applySync(event.quantitySent(), event.occurredAt());
        MarketplaceStockProjection saved = projectionRepository.save(projection);

        StockMovement movement = StockMovement.newRecord(
                event.eventId(),
                event.accountId(),
                event.sku(),
                event.marketplace(),
                MovementType.STOCK_SYNC_SENT,
                0,
                saved.quantitySynced(),
                event.source(),
                null,
                event.occurredAt());
        movementRepository.append(movement);
    }

    private void handleMarketplaceStockRestored(StockEvent.MarketplaceStockRestored event) {
        MarketplaceStockProjection projection = projectionRepository
                .findByKey(event.accountId(), event.sku(), event.marketplace())
                .orElseGet(() -> MarketplaceStockProjection.empty(event.accountId(), event.sku(), event.marketplace()));

        projection.registerRestore(event.occurredAt());
        MarketplaceStockProjection saved = projectionRepository.save(projection);

        StockMovement movement = StockMovement.newRecord(
                event.eventId(),
                event.accountId(),
                event.sku(),
                event.marketplace(),
                MovementType.MARKETPLACE_STOCK_RESTORED,
                0,
                saved.quantitySynced(),
                event.source(),
                null,
                event.occurredAt());
        movementRepository.append(movement);
    }

    private void applyDeferredCompensation(StockEvent.OrderCreated event, OrderState state) {
        int pending = state.pendingQuantity();
        state.transitionToCreatedThenCancelled(event.sku(), event.quantity(), event.occurredAt());
        orderStateRepository.save(state);

        applyDeltaToMaster(event, -event.quantity(), MovementType.ORDER_CREATED, null);
        applyDeltaToMaster(event, pending, MovementType.DEFERRED_COMPENSATION, FLAG_DEFERRED);
    }

    private void applyDeltaToMaster(StockEvent event, int delta, MovementType type, String extraFlag) {
        StockBalance balance = balanceRepository
                .findByAccountAndSku(event.accountId(), event.sku())
                .orElseGet(() -> StockBalance.empty(event.accountId(), event.sku()));

        balance.applyDelta(delta, event.occurredAt());
        StockBalance saved = balanceRepository.save(balance);

        String flags = combineFlags(saved.isNegative() ? FLAG_NEGATIVE_BALANCE : null, extraFlag);
        StockMovement movement = StockMovement.newRecord(
                event.eventId(),
                event.accountId(),
                event.sku(),
                event.marketplace(),
                type,
                delta,
                saved.availableQuantity(),
                event.source(),
                flags,
                event.occurredAt());
        movementRepository.append(movement);
    }

    private void recordLogicalDuplicate(StockEvent event, MovementType originalType) {
        int currentBalance = currentMasterQuantity(event.accountId(), event.sku());
        StockMovement movement = StockMovement.newRecord(
                event.eventId(),
                event.accountId(),
                event.sku(),
                event.marketplace(),
                MovementType.LOGICAL_DUPLICATE,
                0,
                currentBalance,
                event.source(),
                combineFlags(FLAG_LOGICAL_DUPLICATE, originalType.name()),
                event.occurredAt());
        movementRepository.append(movement);
    }

    private int currentMasterQuantity(String accountId, String sku) {
        return balanceRepository.findByAccountAndSku(accountId, sku)
                .map(StockBalance::availableQuantity)
                .orElse(0);
    }

    private static String combineFlags(String... flags) {
        StringBuilder builder = new StringBuilder();
        for (String flag : flags) {
            if (flag == null || flag.isBlank()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(flag);
        }
        return builder.length() == 0 ? null : builder.toString();
    }

    @Override
    public Optional<StockBalance> findBalance(String accountId, String sku) {
        return balanceRepository.findByAccountAndSku(accountId, sku);
    }

    @Override
    public List<StockMovement> findMovements(String accountId, String sku, int page, int size) {
        return movementRepository.findByAccountAndSku(accountId, sku, page, size);
    }

    @Override
    public List<MarketplaceStockProjection> findProjections(String accountId, String sku) {
        return projectionRepository.findAllByAccountAndSku(accountId, sku);
    }

    @Override
    public Optional<OrderState> findOrderState(String marketplace, String accountId, String externalOrderId) {
        return orderStateRepository.findByKey(marketplace, accountId, externalOrderId);
    }

    @Override
    public InconsistencyReport findInconsistencies(String accountId, String sku, String type, int page, int size) {
        boolean wantsMovements = type == null || type.isBlank() || TYPE_FLAGGED_MOVEMENT.equalsIgnoreCase(type);
        boolean wantsPending = type == null || type.isBlank() || TYPE_PENDING_ORDER.equalsIgnoreCase(type);

        List<StockMovement> movements = wantsMovements
                ? movementRepository.findFlagged(accountId, sku, page, size)
                : Collections.emptyList();
        List<OrderState> pending = wantsPending
                ? orderStateRepository.findPending(accountId, sku, page, size)
                : Collections.emptyList();

        return new InconsistencyReport(movements, pending);
    }
}
