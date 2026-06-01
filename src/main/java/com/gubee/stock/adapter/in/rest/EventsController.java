package com.gubee.stock.adapter.in.rest;

import com.gubee.stock.adapter.in.rest.dto.EventAcceptedResponse;
import com.gubee.stock.adapter.in.rest.dto.StockEventMessage;
import com.gubee.stock.domain.port.out.StockEventPublisher;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/events")
@Tag(name = "Events", description = "Stock and order events ingestion")
public class EventsController {

    private static final Logger log = LoggerFactory.getLogger(EventsController.class);
    private static final String MDC_EVENT_ID = "eventId";

    private final StockEventPublisher publisher;

    public EventsController(StockEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Operation(summary = "Ingest a stock/order event for asynchronous processing")
    @PostMapping
    public ResponseEntity<EventAcceptedResponse> ingest(@Valid @RequestBody StockEventMessage message) {
        MDC.put(MDC_EVENT_ID, message.eventId());
        try {
            log.info("Received event type={} accountId={} sku={}", message.type(), message.accountId(), message.sku());
            publisher.publish(message.toDomain());
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(EventAcceptedResponse.accepted(message.eventId()));
        } finally {
            MDC.remove(MDC_EVENT_ID);
        }
    }
}
