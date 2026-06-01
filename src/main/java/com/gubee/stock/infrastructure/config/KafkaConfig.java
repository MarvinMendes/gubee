package com.gubee.stock.infrastructure.config;

import com.gubee.stock.adapter.in.rest.dto.StockEventMessage;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.util.Map;

@EnableKafka
@Configuration
@EnableConfigurationProperties(KafkaTopicsProperties.class)
public class KafkaConfig {

    private final KafkaTopicsProperties properties;

    public KafkaConfig(KafkaTopicsProperties properties) {
        this.properties = properties;
    }

    @Bean
    public NewTopic stockEventsTopic(@Value("${app.kafka.partitions:3}") int partitions) {
        return TopicBuilder.name(properties.topics().stockEvents())
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic stockEventsDltTopic() {
        return TopicBuilder.name(properties.topics().stockEventsDlt())
                .partitions(1)
                .replicas(1)
                .build();
    }

    /**
     * Retry up to 4 times with a 1s fixed back-off; on exhaustion the record is
     * routed to the DLT so the consumer never gets stuck.
     */
    @Bean
    public DefaultErrorHandler errorHandler(KafkaTemplate<String, Object> kafkaTemplate) {
        FixedBackOff backOff = new FixedBackOff(1_000L, 4L);

        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> new org.apache.kafka.common.TopicPartition(properties.topics().stockEventsDlt(), 0)
        );

        return new DefaultErrorHandler(recoverer, backOff);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, StockEventMessage> stockEventListenerContainerFactory(
            ConsumerFactory<String, StockEventMessage> consumerFactory,
            DefaultErrorHandler errorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, StockEventMessage> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setConcurrency(properties.consumer().concurrency());
        factory.setCommonErrorHandler(errorHandler);
        factory.getContainerProperties().setObservationEnabled(true);
        return factory;
    }

    @Bean
    public Map<String, String> kafkaTopicNames() {
        return Map.of(
                "stockEvents", properties.topics().stockEvents(),
                "stockEventsDlt", properties.topics().stockEventsDlt()
        );
    }
}
