package com.gubee.stock.domain.service;

import com.gubee.stock.domain.model.MovementType;
import com.gubee.stock.domain.model.StockBalance;
import com.gubee.stock.domain.model.StockEvent;
import com.gubee.stock.domain.model.StockMovement;
import com.gubee.stock.domain.port.out.ProcessedEventRepository;
import com.gubee.stock.domain.port.out.StockBalanceRepository;
import com.gubee.stock.domain.port.out.StockMovementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StockReconciliationServiceTest {

    private StockBalanceRepository balanceRepository;
    private StockMovementRepository movementRepository;
    private ProcessedEventRepository processedEventRepository;
    private StockReconciliationService service;

    @BeforeEach
    void setUp() {
        balanceRepository = mock(StockBalanceRepository.class);
        movementRepository = mock(StockMovementRepository.class);
        processedEventRepository = mock(ProcessedEventRepository.class);
        service = new StockReconciliationService(balanceRepository, movementRepository, processedEventRepository);
    }

    @Test
    @DisplayName("ORDER_CREATED decreases the balance and appends a movement")
    void shouldApplyOrderCreated() {
        when(processedEventRepository.markIfAbsent("evt-1")).thenReturn(true);
        when(balanceRepository.findByAccountAndSku("acc", "SKU-1"))
                .thenReturn(Optional.of(new StockBalance("acc", "SKU-1", 10, 0L, OffsetDateTime.now())));
        when(balanceRepository.save(any(StockBalance.class))).thenAnswer(inv -> inv.getArgument(0));

        boolean applied = service.process(new StockEvent.OrderCreated(
                "evt-1", "acc", "SKU-1", 3, "ORD-1", "MERCADO_LIVRE", OffsetDateTime.parse("2026-05-28T10:00:00Z")));

        assertThat(applied).isTrue();

        ArgumentCaptor<StockBalance> balanceCaptor = ArgumentCaptor.forClass(StockBalance.class);
        verify(balanceRepository).save(balanceCaptor.capture());
        assertThat(balanceCaptor.getValue().availableQuantity()).isEqualTo(7);

        ArgumentCaptor<StockMovement> movementCaptor = ArgumentCaptor.forClass(StockMovement.class);
        verify(movementRepository).append(movementCaptor.capture());
        assertThat(movementCaptor.getValue().type()).isEqualTo(MovementType.ORDER_CREATED);
        assertThat(movementCaptor.getValue().quantityChange()).isEqualTo(-3);
        assertThat(movementCaptor.getValue().balanceAfter()).isEqualTo(7);
    }

    @Test
    @DisplayName("Duplicate event is skipped and no state changes")
    void shouldSkipDuplicate() {
        when(processedEventRepository.markIfAbsent("evt-1")).thenReturn(false);

        boolean applied = service.process(new StockEvent.OrderCreated(
                "evt-1", "acc", "SKU-1", 3, "ORD-1", "MERCADO_LIVRE", OffsetDateTime.now()));

        assertThat(applied).isFalse();
        verify(balanceRepository, never()).save(any());
        verify(movementRepository, never()).append(any());
    }

    @Test
    @DisplayName("Creates an empty balance when no record exists yet")
    void shouldCreateBalanceWhenAbsent() {
        when(processedEventRepository.markIfAbsent(anyString())).thenReturn(true);
        when(balanceRepository.findByAccountAndSku("acc", "SKU-2")).thenReturn(Optional.empty());
        when(balanceRepository.save(any(StockBalance.class))).thenAnswer(inv -> inv.getArgument(0));

        boolean applied = service.process(new StockEvent.OrderCreated(
                "evt-2", "acc", "SKU-2", 0, "ORD-2", "AMAZON", OffsetDateTime.now()));

        assertThat(applied).isTrue();
        verify(balanceRepository).save(any(StockBalance.class));
    }
}
