package com.gubee.stock.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gubee.stock.adapter.in.rest.dto.StockEventMessage;
import com.gubee.stock.adapter.out.persistence.jpa.OrderStateJpaRepository;
import com.gubee.stock.adapter.out.persistence.jpa.StockMovementJpaRepository;
import com.gubee.stock.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class InconsistenciesFlowIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private StockMovementJpaRepository movementRepository;

    @Autowired
    private OrderStateJpaRepository orderStateRepository;

    private RestClient client;

    @BeforeEach
    void setUp() {
        client = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void exposesNegativeBalanceMovementAndPendingCancellation() throws Exception {
        String accountId = "acc-incon-" + UUID.randomUUID();
        String sku = "SKU-incon-" + UUID.randomUUID();
        String externalOrderId = "ORD-incon-" + UUID.randomUUID();
        String marketplace = "MERCADO_LIVRE";
        OffsetDateTime now = OffsetDateTime.now();

        // 1) ORDER_CREATED on a SKU with no prior stock -> NEGATIVE_BALANCE flag
        post(new StockEventMessage.OrderCreated(
                "evt-neg-" + UUID.randomUUID(),
                StockEventMessage.EventType.ORDER_CREATED,
                now,
                marketplace,
                accountId,
                "ORD-other-" + UUID.randomUUID(),
                sku,
                5));

        // 2) ORDER_CANCELLED without a matching CREATE -> PENDING_CANCEL + OUT_OF_ORDER
        post(new StockEventMessage.OrderCancelled(
                "evt-pend-" + UUID.randomUUID(),
                StockEventMessage.EventType.ORDER_CANCELLED,
                now.plusMinutes(1),
                marketplace,
                accountId,
                externalOrderId,
                sku,
                3));

        await().atMost(20, TimeUnit.SECONDS).untilAsserted(() -> {
            assertThat(movementRepository.findFlagged(accountId, sku,
                    org.springframework.data.domain.PageRequest.of(0, 10)).getTotalElements())
                    .isGreaterThanOrEqualTo(2);
            assertThat(orderStateRepository.findById(
                    new com.gubee.stock.adapter.out.persistence.jpa.OrderStateId(
                            marketplace, accountId, externalOrderId)))
                    .isPresent();
        });

        String json = client.get()
                .uri("/inconsistencies?accountId={a}&sku={s}", accountId, sku)
                .retrieve()
                .body(String.class);

        JsonNode root = objectMapper.readTree(json);
        JsonNode flagged = root.get("flaggedMovements");
        JsonNode pending = root.get("pendingOrders");

        assertThat(flagged.isArray()).isTrue();
        assertThat(flagged.size()).isGreaterThanOrEqualTo(2);
        boolean hasNegativeBalance = false;
        boolean hasOutOfOrder = false;
        for (JsonNode m : flagged) {
            String flags = m.get("flags").asText();
            if (flags.contains("NEGATIVE_BALANCE")) hasNegativeBalance = true;
            if (flags.contains("OUT_OF_ORDER")) hasOutOfOrder = true;
        }
        assertThat(hasNegativeBalance).as("NEGATIVE_BALANCE flag present").isTrue();
        assertThat(hasOutOfOrder).as("OUT_OF_ORDER flag present").isTrue();

        assertThat(pending.isArray()).isTrue();
        assertThat(pending.size()).isEqualTo(1);
        assertThat(pending.get(0).get("status").asText()).isEqualTo("PENDING_CANCEL");
        assertThat(pending.get(0).get("externalOrderId").asText()).isEqualTo(externalOrderId);
    }

    @Test
    void typeFilterReturnsOnlyTheRequestedSlice() throws Exception {
        String accountId = "acc-filter-" + UUID.randomUUID();
        String sku = "SKU-filter-" + UUID.randomUUID();
        String marketplace = "MERCADO_LIVRE";
        OffsetDateTime now = OffsetDateTime.now();

        post(new StockEventMessage.OrderCancelled(
                "evt-fp-" + UUID.randomUUID(),
                StockEventMessage.EventType.ORDER_CANCELLED,
                now,
                marketplace,
                accountId,
                "ORD-filter-" + UUID.randomUUID(),
                sku,
                1));

        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() ->
                assertThat(orderStateRepository.findByStatus(
                        com.gubee.stock.domain.model.OrderState.Status.PENDING_CANCEL,
                        accountId, sku, org.springframework.data.domain.PageRequest.of(0, 10))
                        .getTotalElements()).isEqualTo(1));

        String onlyPending = client.get()
                .uri("/inconsistencies?accountId={a}&sku={s}&type=PENDING_ORDER", accountId, sku)
                .retrieve()
                .body(String.class);
        JsonNode onlyPendingNode = objectMapper.readTree(onlyPending);
        assertThat(onlyPendingNode.get("flaggedMovements").size()).isZero();
        assertThat(onlyPendingNode.get("pendingOrders").size()).isEqualTo(1);

        String onlyFlagged = client.get()
                .uri("/inconsistencies?accountId={a}&sku={s}&type=FLAGGED_MOVEMENT", accountId, sku)
                .retrieve()
                .body(String.class);
        JsonNode onlyFlaggedNode = objectMapper.readTree(onlyFlagged);
        assertThat(onlyFlaggedNode.get("pendingOrders").size()).isZero();
        assertThat(onlyFlaggedNode.get("flaggedMovements").size()).isGreaterThanOrEqualTo(1);
    }

    private void post(StockEventMessage payload) throws Exception {
        client.post()
                .uri("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .body(objectMapper.writeValueAsString(payload))
                .retrieve()
                .toBodilessEntity();
    }
}
