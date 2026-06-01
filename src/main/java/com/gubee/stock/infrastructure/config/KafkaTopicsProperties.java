package com.gubee.stock.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaTopicsProperties(Topics topics, Consumer consumer) {

    public record Topics(String stockEvents, String stockEventsDlt) {
    }

    public record Consumer(int concurrency) {
    }
}
