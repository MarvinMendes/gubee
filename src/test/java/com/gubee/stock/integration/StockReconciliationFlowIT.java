package com.gubee.stock.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gubee.stock.adapter.in.rest.dto.StockEventMessage;
import com.gubee.stock.adapter.out.persistence.jpa.ProcessedEventJpaRepository;
import com.gubee.stock.adapter.out.persistence.jpa.StockBalanceId;
import com.gubee.stock.adapter.out.persistence.jpa.StockBalanceJpaRepository;
import com.gubee.stock.adapter.out.persistence.jpa.StockMovementJpaRepository;
import com.gubee.stock.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.time.OffsetDateTime;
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
    private ObjectMapper objectMapper;

    @Value("${app.kafka.topics.stock-events}")
    private String topic;

    private RestClient client;

    @BeforeEach
    void setUp() {
        client = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void postEventShouldFlowThroughKafkaAndUpdateBalance() throws Exception {
        String accountId = "acc-" + UUID.randomUUID();
        String sku = "SKU-" + UUID.randomUUID();
        String eventId = "evt-" + UUID.randomUUID();

        StockEventMessage payload = new StockEventMessage(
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

        StockEventMessage payload = new StockEventMessage(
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
}
