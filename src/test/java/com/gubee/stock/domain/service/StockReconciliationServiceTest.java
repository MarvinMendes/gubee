package com.gubee.stock.domain.service;

import com.gubee.stock.domain.model.MarketplaceStockProjection;
import com.gubee.stock.domain.model.MovementType;
import com.gubee.stock.domain.model.OrderState;
import com.gubee.stock.domain.model.StockBalance;
import com.gubee.stock.domain.model.StockEvent;
import com.gubee.stock.domain.model.StockMovement;
import com.gubee.stock.domain.port.out.MarketplaceStockProjectionRepository;
import com.gubee.stock.domain.port.out.OrderStateRepository;
import com.gubee.stock.domain.port.out.ProcessedEventRepository;
import com.gubee.stock.domain.port.out.StockBalanceRepository;
import com.gubee.stock.domain.port.out.StockMovementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StockReconciliationServiceTest {

    private static final String ACCOUNT = "account-001";
    private static final String SKU = "ABC-123";
    private static final String MARKETPLACE = "MERCADO_LIVRE";

    private StockBalanceRepository balanceRepository;
    private StockMovementRepository movementRepository;
    private ProcessedEventRepository processedEventRepository;
    private OrderStateRepository orderStateRepository;
    private MarketplaceStockProjectionRepository projectionRepository;
    private StockReconciliationService service;

    private final Map<String, StockBalance> balanceStore = new HashMap<>();
    private final Map<String, MarketplaceStockProjection> projectionStore = new HashMap<>();

    @BeforeEach
    void setUp() {
        balanceRepository = mock(StockBalanceRepository.class);
        movementRepository = mock(StockMovementRepository.class);
        processedEventRepository = mock(ProcessedEventRepository.class);
        orderStateRepository = mock(OrderStateRepository.class);
        projectionRepository = mock(MarketplaceStockProjectionRepository.class);
        service = new StockReconciliationService(
                balanceRepository, movementRepository, processedEventRepository,
                orderStateRepository, projectionRepository);

        balanceStore.clear();
        projectionStore.clear();
        when(processedEventRepository.markIfAbsent(anyString())).thenReturn(true);
        when(balanceRepository.findByAccountAndSku(anyString(), anyString()))
                .thenAnswer(inv -> Optional.ofNullable(balanceStore.get(key(inv.getArgument(0), inv.getArgument(1)))));
        when(balanceRepository.save(any(StockBalance.class))).thenAnswer(inv -> {
            StockBalance saved = inv.getArgument(0);
            balanceStore.put(key(saved.accountId(), saved.sku()), saved);
            return saved;
        });
        when(orderStateRepository.findForUpdate(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(orderStateRepository.save(any(OrderState.class))).thenAnswer(inv -> inv.getArgument(0));
        when(projectionRepository.findByKey(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> Optional.ofNullable(projectionStore.get(projectionKey(
                        inv.getArgument(0), inv.getArgument(1), inv.getArgument(2)))));
        when(projectionRepository.save(any(MarketplaceStockProjection.class))).thenAnswer(inv -> {
            MarketplaceStockProjection saved = inv.getArgument(0);
            projectionStore.put(projectionKey(saved.accountId(), saved.sku(), saved.marketplace()), saved);
            return saved;
        });
    }

    @Test
    @DisplayName("5.1 - duplicate eventId is skipped without side effects")
    void shouldSkipDuplicateEvent() {
        when(processedEventRepository.markIfAbsent("evt-1")).thenReturn(false);

        boolean applied = service.process(new StockEvent.OrderCreated(
                "evt-1", ACCOUNT, SKU, 3, "ORD-1", MARKETPLACE, OffsetDateTime.now()));

        assertThat(applied).isFalse();
        verify(balanceRepository, never()).save(any());
        verify(movementRepository, never()).append(any());
        verify(orderStateRepository, never()).save(any());
    }

    @Test
    @DisplayName("ORDER_CREATED debits master and creates ORDER_CREATED movement")
    void shouldApplyOrderCreated() {
        seedBalance(10);

        boolean applied = service.process(new StockEvent.OrderCreated(
                "evt-1", ACCOUNT, SKU, 3, "ORD-1", MARKETPLACE, OffsetDateTime.now()));

        assertThat(applied).isTrue();
        assertThat(currentBalance()).isEqualTo(7);

        StockMovement movement = captureMovement();
        assertThat(movement.type()).isEqualTo(MovementType.ORDER_CREATED);
        assertThat(movement.quantityChange()).isEqualTo(-3);
        assertThat(movement.balanceAfter()).isEqualTo(7);
        assertThat(movement.marketplace()).isEqualTo(MARKETPLACE);
        assertThat(movement.flags()).isNull();
    }

    @Test
    @DisplayName("5.4 - negative master balance is flagged NEGATIVE_BALANCE in the movement")
    void shouldFlagNegativeBalance() {
        seedBalance(1);

        service.process(new StockEvent.OrderCreated(
                "evt-1", ACCOUNT, SKU, 3, "ORD-1", MARKETPLACE, OffsetDateTime.now()));

        StockMovement movement = captureMovement();
        assertThat(movement.balanceAfter()).isEqualTo(-2);
        assertThat(movement.flags()).contains("NEGATIVE_BALANCE");
    }

    @Test
    @DisplayName("ORDER_CANCELLED with prior CREATED credits master and transitions to CANCELLED")
    void shouldApplyOrderCancelledAfterCreated() {
        seedBalance(7);
        OrderState createdState = OrderState.created(MARKETPLACE, ACCOUNT, "ORD-1", SKU, 3, OffsetDateTime.now());
        when(orderStateRepository.findForUpdate(MARKETPLACE, ACCOUNT, "ORD-1"))
                .thenReturn(Optional.of(createdState));

        service.process(new StockEvent.OrderCancelled(
                "evt-2", ACCOUNT, SKU, 3, "ORD-1", MARKETPLACE, OffsetDateTime.now()));

        assertThat(currentBalance()).isEqualTo(10);

        StockMovement movement = captureMovement();
        assertThat(movement.type()).isEqualTo(MovementType.ORDER_CANCELLED);
        assertThat(movement.quantityChange()).isEqualTo(3);
    }

    @Test
    @DisplayName("5.3 - ORDER_CANCELLED arriving without prior CREATED parks as PENDING_CANCEL and does not move balance")
    void shouldParkOrphanCancellation() {
        seedBalance(10);

        service.process(new StockEvent.OrderCancelled(
                "evt-2", ACCOUNT, SKU, 3, "ORD-1", MARKETPLACE, OffsetDateTime.now()));

        assertThat(currentBalance()).isEqualTo(10);

        ArgumentCaptor<OrderState> stateCaptor = ArgumentCaptor.forClass(OrderState.class);
        verify(orderStateRepository).save(stateCaptor.capture());
        assertThat(stateCaptor.getValue().status()).isEqualTo(OrderState.Status.PENDING_CANCEL);
        assertThat(stateCaptor.getValue().pendingQuantity()).isEqualTo(3);

        StockMovement movement = captureMovement();
        assertThat(movement.type()).isEqualTo(MovementType.PENDING_CANCEL_DEFERRED);
        assertThat(movement.quantityChange()).isZero();
        assertThat(movement.flags()).contains("OUT_OF_ORDER");
    }

    @Test
    @DisplayName("5.3 - ORDER_CREATED matching a PENDING_CANCEL applies deferred compensation atomically")
    void shouldApplyDeferredCompensation() {
        seedBalance(10);
        OrderState pending = OrderState.pendingCancel(MARKETPLACE, ACCOUNT, "ORD-1", SKU, 3, OffsetDateTime.now());
        when(orderStateRepository.findForUpdate(MARKETPLACE, ACCOUNT, "ORD-1"))
                .thenReturn(Optional.of(pending));

        service.process(new StockEvent.OrderCreated(
                "evt-1", ACCOUNT, SKU, 3, "ORD-1", MARKETPLACE, OffsetDateTime.now()));

        assertThat(currentBalance()).isEqualTo(10);
        List<StockMovement> movements = captureMovements();
        assertThat(movements).hasSize(2);
        assertThat(movements.get(0).type()).isEqualTo(MovementType.ORDER_CREATED);
        assertThat(movements.get(0).quantityChange()).isEqualTo(-3);
        assertThat(movements.get(1).type()).isEqualTo(MovementType.DEFERRED_COMPENSATION);
        assertThat(movements.get(1).quantityChange()).isEqualTo(3);
        assertThat(movements.get(1).flags()).contains("DEFERRED");
    }

    @Test
    @DisplayName("5.2 - repeated CANCELLED for an already CANCELLED order is recorded as LOGICAL_DUPLICATE")
    void shouldRecordLogicalDuplicate() {
        seedBalance(10);
        OrderState cancelled = new OrderState(MARKETPLACE, ACCOUNT, "ORD-1", SKU, 3,
                OrderState.Status.CANCELLED, 0, 1L, OffsetDateTime.now());
        when(orderStateRepository.findForUpdate(MARKETPLACE, ACCOUNT, "ORD-1"))
                .thenReturn(Optional.of(cancelled));

        service.process(new StockEvent.OrderCancelled(
                "evt-9", ACCOUNT, SKU, 3, "ORD-1", MARKETPLACE, OffsetDateTime.now()));

        assertThat(currentBalance()).isEqualTo(10);

        StockMovement movement = captureMovement();
        assertThat(movement.type()).isEqualTo(MovementType.LOGICAL_DUPLICATE);
        assertThat(movement.flags()).contains("LOGICAL_DUPLICATE").contains("ORDER_CANCELLED");
        verify(balanceRepository, never()).save(any());
    }

    @Test
    @DisplayName("STOCK_ADJUSTED sets the master balance to the absolute value and records the delta")
    void shouldApplyStockAdjusted() {
        seedBalance(2);

        service.process(new StockEvent.StockAdjusted(
                "evt-3", ACCOUNT, SKU, 10, "manual_adjustment", OffsetDateTime.now()));

        assertThat(currentBalance()).isEqualTo(10);
        StockMovement movement = captureMovement();
        assertThat(movement.type()).isEqualTo(MovementType.STOCK_ADJUSTED_SET);
        assertThat(movement.quantityChange()).isEqualTo(8);
        assertThat(movement.balanceAfter()).isEqualTo(10);
        assertThat(movement.marketplace()).isNull();
        assertThat(movement.source()).isEqualTo("manual_adjustment");
    }

    @Test
    @DisplayName("STOCK_SYNC_SENT updates only the marketplace projection, not the master")
    void shouldApplyStockSyncSent() {
        seedBalance(10);

        service.process(new StockEvent.StockSyncSent(
                "evt-4", ACCOUNT, SKU, 8, MARKETPLACE, OffsetDateTime.now()));

        assertThat(currentBalance()).isEqualTo(10);

        ArgumentCaptor<MarketplaceStockProjection> projCaptor = ArgumentCaptor.forClass(MarketplaceStockProjection.class);
        verify(projectionRepository).save(projCaptor.capture());
        assertThat(projCaptor.getValue().quantitySynced()).isEqualTo(8);

        StockMovement movement = captureMovement();
        assertThat(movement.type()).isEqualTo(MovementType.STOCK_SYNC_SENT);
        assertThat(movement.quantityChange()).isZero();
        assertThat(movement.balanceAfter()).isEqualTo(8);
        assertThat(movement.marketplace()).isEqualTo(MARKETPLACE);
    }

    @Test
    @DisplayName("MARKETPLACE_STOCK_RESTORED is informational (audit only) and does not change projection quantity")
    void shouldRecordMarketplaceRestoreWithoutTouchingProjection() {
        MarketplaceStockProjection existing = new MarketplaceStockProjection(
                ACCOUNT, SKU, MARKETPLACE, 8, MovementType.STOCK_SYNC_SENT, OffsetDateTime.now(), 1L);
        when(projectionRepository.findByKey(ACCOUNT, SKU, MARKETPLACE)).thenReturn(Optional.of(existing));

        service.process(new StockEvent.MarketplaceStockRestored(
                "evt-5", ACCOUNT, SKU, 2, "ORD-1", MARKETPLACE, OffsetDateTime.now()));

        ArgumentCaptor<MarketplaceStockProjection> projCaptor = ArgumentCaptor.forClass(MarketplaceStockProjection.class);
        verify(projectionRepository).save(projCaptor.capture());
        assertThat(projCaptor.getValue().quantitySynced()).isEqualTo(8);
        assertThat(projCaptor.getValue().lastEventType()).isEqualTo(MovementType.MARKETPLACE_STOCK_RESTORED);

        StockMovement movement = captureMovement();
        assertThat(movement.type()).isEqualTo(MovementType.MARKETPLACE_STOCK_RESTORED);
        assertThat(movement.quantityChange()).isZero();
    }

    @Test
    @DisplayName("End-to-end scenario from the challenge: 5 events leave master=10 and projection=8")
    void shouldConvergeEndToEndScenario() {
        OffsetDateTime t0 = OffsetDateTime.parse("2026-05-28T10:00:00Z");

        service.process(new StockEvent.OrderCreated("evt-001", ACCOUNT, SKU, 2, "ML-1", MARKETPLACE, t0));

        OrderState createdState = OrderState.created(MARKETPLACE, ACCOUNT, "ML-1", SKU, 2, t0);
        when(orderStateRepository.findForUpdate(MARKETPLACE, ACCOUNT, "ML-1")).thenReturn(Optional.of(createdState));
        service.process(new StockEvent.OrderCancelled("evt-002", ACCOUNT, SKU, 2, "ML-1", MARKETPLACE, t0.plusMinutes(5)));

        service.process(new StockEvent.StockAdjusted("evt-003", ACCOUNT, SKU, 10, "manual_adjustment", t0.plusMinutes(10)));
        service.process(new StockEvent.StockSyncSent("evt-004", ACCOUNT, SKU, 8, MARKETPLACE, t0.plusMinutes(15)));
        service.process(new StockEvent.MarketplaceStockRestored("evt-005", ACCOUNT, SKU, 2, "ML-1", MARKETPLACE, t0.plusMinutes(20)));

        assertThat(currentBalance()).isEqualTo(10);

        ArgumentCaptor<MarketplaceStockProjection> projCaptor = ArgumentCaptor.forClass(MarketplaceStockProjection.class);
        verify(projectionRepository, org.mockito.Mockito.atLeastOnce()).save(projCaptor.capture());
        assertThat(projCaptor.getAllValues().get(projCaptor.getAllValues().size() - 1).quantitySynced()).isEqualTo(8);
    }

    private void seedBalance(int quantity) {
        balanceStore.put(key(ACCOUNT, SKU),
                new StockBalance(ACCOUNT, SKU, quantity, 0L, OffsetDateTime.now()));
    }

    private int currentBalance() {
        StockBalance balance = balanceStore.get(key(ACCOUNT, SKU));
        return balance == null ? 0 : balance.availableQuantity();
    }

    private StockMovement captureMovement() {
        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(movementRepository).append(captor.capture());
        return captor.getValue();
    }

    private List<StockMovement> captureMovements() {
        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(movementRepository, org.mockito.Mockito.atLeastOnce()).append(captor.capture());
        return captor.getAllValues();
    }

    private static String key(String account, String sku) {
        return account + "|" + sku;
    }

    private static String projectionKey(String account, String sku, String marketplace) {
        return account + "|" + sku + "|" + marketplace;
    }
}
