package com.gubee.stock.domain.port.out;

import com.gubee.stock.domain.model.StockEvent;

public interface StockEventPublisher {

    void publish(StockEvent event);
}
