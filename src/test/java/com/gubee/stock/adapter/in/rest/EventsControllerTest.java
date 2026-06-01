package com.gubee.stock.adapter.in.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gubee.stock.adapter.in.rest.dto.StockEventMessage;
import com.gubee.stock.adapter.in.rest.exception.GlobalExceptionHandler;
import com.gubee.stock.domain.model.StockEvent;
import com.gubee.stock.domain.port.out.StockEventPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.AutoConfigureJsonTesters;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureJsonTesters
@WebMvcTest(EventsController.class)
@Import(GlobalExceptionHandler.class)
class EventsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private StockEventPublisher publisher;

    @Test
    void shouldAcceptOrderCreated() throws Exception {
        StockEventMessage.OrderCreated message = new StockEventMessage.OrderCreated(
                "evt-001",
                StockEventMessage.EventType.ORDER_CREATED,
                OffsetDateTime.parse("2026-05-28T10:00:00Z"),
                "MERCADO_LIVRE",
                "account-001",
                "ML-123456",
                "ABC-123",
                2
        );

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(message)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.eventId").value("evt-001"))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        ArgumentCaptor<StockEvent> captor = ArgumentCaptor.forClass(StockEvent.class);
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue()).isInstanceOf(StockEvent.OrderCreated.class);
        assertThat(captor.getValue().eventId()).isEqualTo("evt-001");
    }

    @Test
    void shouldAcceptStockAdjusted() throws Exception {
        String payload = """
                {
                  "eventId": "evt-003",
                  "type": "STOCK_ADJUSTED",
                  "occurredAt": "2026-05-28T10:10:00Z",
                  "accountId": "account-001",
                  "sku": "ABC-123",
                  "available": 10,
                  "reason": "manual_adjustment"
                }
                """;

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.eventId").value("evt-003"));

        ArgumentCaptor<StockEvent> captor = ArgumentCaptor.forClass(StockEvent.class);
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue()).isInstanceOf(StockEvent.StockAdjusted.class);
    }

    @Test
    void shouldAcceptStockSyncSent() throws Exception {
        String payload = """
                {
                  "eventId": "evt-004",
                  "type": "STOCK_SYNC_SENT",
                  "occurredAt": "2026-05-28T10:15:00Z",
                  "marketplace": "MERCADO_LIVRE",
                  "accountId": "account-001",
                  "sku": "ABC-123",
                  "quantitySent": 8
                }
                """;

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted());

        ArgumentCaptor<StockEvent> captor = ArgumentCaptor.forClass(StockEvent.class);
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue()).isInstanceOf(StockEvent.StockSyncSent.class);
    }

    @Test
    void shouldReturn400WhenOrderCreatedIsInvalid() throws Exception {
        String invalid = """
                {
                  "type": "ORDER_CREATED",
                  "occurredAt": "2026-05-28T10:00:00Z",
                  "accountId": "",
                  "sku": "ABC-123"
                }
                """;

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations").isArray());
    }
}
