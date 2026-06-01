package com.gubee.stock.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gubee.stock.adapter.in.rest.dto.StockEventMessage;
import com.gubee.stock.adapter.out.persistence.jpa.MarketplaceStockProjectionId;
import com.gubee.stock.adapter.out.persistence.jpa.MarketplaceStockProjectionJpaRepository;
import com.gubee.stock.adapter.out.persistence.jpa.OrderStateId;
import com.gubee.stock.adapter.out.persistence.jpa.OrderStateJpaRepository;
import com.gubee.stock.adapter.out.persistence.jpa.ProcessedEventJpaRepository;
import com.gubee.stock.adapter.out.persistence.jpa.StockBalanceId;
import com.gubee.stock.adapter.out.persistence.jpa.StockBalanceJpaRepository;
import com.gubee.stock.adapter.out.persistence.jpa.StockMovementJpaRepository;
import com.gubee.stock.domain.model.OrderState;
import com.gubee.stock.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class StockReconciliationFlowIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private StockBalanceJpaRepository balanceRepository;

    @Autowired
    private StockMovementJpaRepository movementRepository;

    @Autowired
    private ProcessedEventJpaRepository processedEventRepository;

    @Autowired
    private OrderStateJpaRepository orderStateRepository;

    @Autowired
    private MarketplaceStockProjectionJpaRepository projectionRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private RestClient client;

    @BeforeEach
    void setUp() {
        client = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void orderCreatedFlowsThroughKafkaAndUpdatesBalance() throws Exception {
        String accountId = "acc-" + UUID.randomUUID();
        String sku = "SKU-" + UUID.randomUUID();
        String eventId = "evt-" + UUID.randomUUID();

        StockEventMessage payload = new StockEventMessage.OrderCreated(
                eventId,
                StockEventMessage.EventType.ORDER_CREATED,
                OffsetDateTime.now(),
                "MERCADO_LIVRE",
                accountId,
                "ORD-" + eventId,
                sku,
                3
        );

        var response = client.post()
                .uri("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .body(objectMapper.writeValueAsString(payload))
                .retrieve()
                .toBodilessEntity();

        assertThat(response.getStatusCode().value()).isEqualTo(202);

        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            assertThat(processedEventRepository.existsById(eventId)).isTrue();
            assertThat(balanceRepository.findById(new StockBalanceId(accountId, sku)))
                    .isPresent()
                    .get()
                    .satisfies(b -> assertThat(b.getAvailableQuantity()).isEqualTo(-3));
            assertThat(movementRepository.findByAccountIdAndSkuOrderByOccurredAtDesc(accountId, sku, PageRequest.of(0, 10)).getTotalElements())
                    .isEqualTo(1);
        });
    }

    @Test
    void duplicateEventIsProcessedOnlyOnce() throws Exception {
        String accountId = "acc-" + UUID.randomUUID();
        String sku = "SKU-" + UUID.randomUUID();
        String eventId = "evt-dup-" + UUID.randomUUID();

        StockEventMessage payload = new StockEventMessage.OrderCreated(
                eventId,
                StockEventMessage.EventType.ORDER_CREATED,
                OffsetDateTime.now(),
                "MERCADO_LIVRE",
                accountId,
                "ORD-" + eventId,
                sku,
                1
        );
        String body = objectMapper.writeValueAsString(payload);

        for (int i = 0; i < 3; i++) {
            client.post().uri("/events").contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().toBodilessEntity();
        }

        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            assertThat(movementRepository.findByAccountIdAndSkuOrderByOccurredAtDesc(accountId, sku, PageRequest.of(0, 10)).getTotalElements())
                    .isEqualTo(1);
            assertThat(balanceRepository.findById(new StockBalanceId(accountId, sku)))
                    .get()
                    .satisfies(b -> assertThat(b.getAvailableQuantity()).isEqualTo(-1));
        });
    }

    @Test
    void challengeScenarioConvergesOutOfOrder() throws Exception {
        String accountId = "acc-" + UUID.randomUUID();
        String sku = "SKU-" + UUID.randomUUID();
        String externalOrderId = "ML-" + UUID.randomUUID();
        String marketplace = "MERCADO_LIVRE";
        OffsetDateTime t0 = OffsetDateTime.now();

        // Intentionally shuffled to validate idempotency (5.1) + out-of-order
        // (5.3). The Kafka partition key is accountId|sku so order is preserved
        // for ORDER and ADJUST events, but the CANCEL physically arrives before
        // the CREATE here at the REST boundary to exercise PENDING_CANCEL.
        List<StockEventMessage> events = List.of(
                new StockEventMessage.OrderCancelled(
                        "evt-002", StockEventMessage.EventType.ORDER_CANCELLED, t0.plusMinutes(5),
                        marketplace, accountId, externalOrderId, sku, 2),
                new StockEventMessage.OrderCreated(
                        "evt-001", StockEventMessage.EventType.ORDER_CREATED, t0,
                        marketplace, accountId, externalOrderId, sku, 2),
                new StockEventMessage.StockAdjusted(
                        "evt-003", StockEventMessage.EventType.STOCK_ADJUSTED, t0.plusMinutes(10),
                        accountId, sku, 10, "manual_adjustment"),
                new StockEventMessage.StockSyncSent(
                        "evt-004", StockEventMessage.EventType.STOCK_SYNC_SENT, t0.plusMinutes(15),
                        marketplace, accountId, sku, 8),
                new StockEventMessage.MarketplaceStockRestored(
                        "evt-005", StockEventMessage.EventType.MARKETPLACE_STOCK_RESTORED, t0.plusMinutes(20),
                        marketplace, accountId, externalOrderId, sku, 2)
        );

        for (StockEventMessage payload : events) {
            client.post()
                    .uri("/events")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(objectMapper.writeValueAsString(payload))
                    .retrieve()
                    .toBodilessEntity();
        }

        await().atMost(30, TimeUnit.SECONDS).untilAsserted(() -> {
            assertThat(processedEventRepository.count()).isGreaterThanOrEqualTo(5);
            assertThat(balanceRepository.findById(new StockBalanceId(accountId, sku)))
                    .get()
                    .satisfies(b -> assertThat(b.getAvailableQuantity()).isEqualTo(10));
            assertThat(projectionRepository.findById(new MarketplaceStockProjectionId(accountId, sku, marketplace)))
                    .get()
                    .satisfies(p -> assertThat(p.toDomain().quantitySynced()).isEqualTo(8));
            assertThat(orderStateRepository.findById(new OrderStateId(marketplace, accountId, externalOrderId)))
                    .get()
                    .satisfies(o -> assertThat(o.toDomain().status()).isEqualTo(OrderState.Status.CANCELLED));
        });
    }
}
