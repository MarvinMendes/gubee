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
    void shouldAcceptValidEvent() throws Exception {
        StockEventMessage message = new StockEventMessage(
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
    void shouldReturn400WhenPayloadIsInvalid() throws Exception {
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
