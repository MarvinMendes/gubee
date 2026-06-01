package com.gubee.stock.adapter.out.messaging.kafka;

import com.gubee.stock.adapter.in.rest.dto.StockEventMessage;
import com.gubee.stock.domain.model.StockEvent;
import com.gubee.stock.domain.port.out.StockEventPublisher;
import com.gubee.stock.infrastructure.config.KafkaTopicsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * Outbound adapter implementing the {@link StockEventPublisher} port.
 * Partition key is {@code accountId|sku} for every event type (including
 * marketplace-agnostic events like {@code STOCK_ADJUSTED}) so that all
 * events touching the same logical stock entry land on the same partition.
 * This is what guarantees ordering across REST and Kafka.
 */
@Component
public class KafkaStockEventPublisher implements StockEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaStockEventPublisher.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final KafkaTopicsProperties properties;

    public KafkaStockEventPublisher(KafkaTemplate<String, Object> kafkaTemplate, KafkaTopicsProperties properties) {
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
    }

    @Override
    public void publish(StockEvent event) {
        String key = partitionKey(event.accountId(), event.sku());
        StockEventMessage message = toMessage(event);
        log.debug("Publishing event eventId={} type={} key={} topic={}",
                event.eventId(), message.type(), key, properties.topics().stockEvents());
        kafkaTemplate.send(properties.topics().stockEvents(), key, message);
    }

    private static String partitionKey(String accountId, String sku) {
        return accountId + "|" + sku;
    }

    private static StockEventMessage toMessage(StockEvent event) {
        OffsetDateTime occurredAt = nonNullOccurred(event.occurredAt());
        if (event instanceof StockEvent.OrderCreated e) {
            return new StockEventMessage.OrderCreated(
                    e.eventId(),
                    StockEventMessage.EventType.ORDER_CREATED,
                    occurredAt,
                    e.marketplace(),
                    e.accountId(),
                    e.externalOrderId(),
                    e.sku(),
                    e.quantity());
        }
        if (event instanceof StockEvent.OrderCancelled e) {
            return new StockEventMessage.OrderCancelled(
                    e.eventId(),
                    StockEventMessage.EventType.ORDER_CANCELLED,
                    occurredAt,
                    e.marketplace(),
                    e.accountId(),
                    e.externalOrderId(),
                    e.sku(),
                    e.quantity());
        }
        if (event instanceof StockEvent.StockAdjusted e) {
            return new StockEventMessage.StockAdjusted(
                    e.eventId(),
                    StockEventMessage.EventType.STOCK_ADJUSTED,
                    occurredAt,
                    e.accountId(),
                    e.sku(),
                    e.available(),
                    e.reason());
        }
        if (event instanceof StockEvent.StockSyncSent e) {
            return new StockEventMessage.StockSyncSent(
                    e.eventId(),
                    StockEventMessage.EventType.STOCK_SYNC_SENT,
                    occurredAt,
                    e.marketplace(),
                    e.accountId(),
                    e.sku(),
                    e.quantitySent());
        }
        if (event instanceof StockEvent.MarketplaceStockRestored e) {
            return new StockEventMessage.MarketplaceStockRestored(
                    e.eventId(),
                    StockEventMessage.EventType.MARKETPLACE_STOCK_RESTORED,
                    occurredAt,
                    e.marketplace(),
                    e.accountId(),
                    e.externalOrderId(),
                    e.sku(),
                    e.quantity());
        }
        throw new IllegalStateException("Unsupported event type: " + event.getClass().getSimpleName());
    }

    private static OffsetDateTime nonNullOccurred(OffsetDateTime occurredAt) {
        return occurredAt != null ? occurredAt : OffsetDateTime.now();
    }
}
