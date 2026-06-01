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
 * Partition key is {@code accountId|sku} so events for the same logical
 * key always land on the same partition - this is what guarantees ordering
 * across REST and Kafka.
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
        log.debug("Publishing event eventId={} key={} topic={}", event.eventId(), key, properties.topics().stockEvents());
        kafkaTemplate.send(properties.topics().stockEvents(), key, message);
    }

    private static String partitionKey(String accountId, String sku) {
        return accountId + "|" + sku;
    }

    private static StockEventMessage toMessage(StockEvent event) {
        if (event instanceof StockEvent.OrderCreated o) {
            return new StockEventMessage(
                    o.eventId(),
                    StockEventMessage.EventType.ORDER_CREATED,
                    nonNullOccurred(o.occurredAt()),
                    o.marketplace(),
                    o.accountId(),
                    o.externalOrderId(),
                    o.sku(),
                    o.quantity()
            );
        }
        throw new IllegalStateException("Unsupported event type: " + event.getClass().getSimpleName());
    }

    private static OffsetDateTime nonNullOccurred(OffsetDateTime occurredAt) {
        return occurredAt != null ? occurredAt : OffsetDateTime.now();
    }
}
