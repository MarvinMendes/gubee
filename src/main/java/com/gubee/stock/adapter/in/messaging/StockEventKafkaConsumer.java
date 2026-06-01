package com.gubee.stock.adapter.in.messaging;

import com.gubee.stock.adapter.in.rest.dto.StockEventMessage;
import com.gubee.stock.domain.port.in.ProcessStockEventUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inbound adapter that drains the {@code stock.events.v1} topic and delegates
 * to the domain. Processing runs inside a single transaction so that
 * {@code processed_event}, {@code stock_balance} and {@code stock_movement}
 * either commit together or roll back together.
 */
@Component
public class StockEventKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(StockEventKafkaConsumer.class);
    private static final String MDC_EVENT_ID = "eventId";

    private final ProcessStockEventUseCase processStockEventUseCase;

    public StockEventKafkaConsumer(ProcessStockEventUseCase processStockEventUseCase) {
        this.processStockEventUseCase = processStockEventUseCase;
    }

    @Transactional
    @KafkaListener(
            topics = "${app.kafka.topics.stock-events}",
            containerFactory = "stockEventListenerContainerFactory"
    )
    public void onMessage(
            @Payload StockEventMessage message,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(value = KafkaHeaders.RECEIVED_PARTITION, required = false) Integer partition) {
        MDC.put(MDC_EVENT_ID, message.eventId());
        try {
            log.info("Consuming event eventId={} type={} key={} partition={}",
                    message.eventId(), message.type(), key, partition);
            boolean applied = processStockEventUseCase.process(message.toDomain());
            if (!applied) {
                log.info("Skipping duplicate event eventId={}", message.eventId());
            }
        } finally {
            MDC.remove(MDC_EVENT_ID);
        }
    }
}
