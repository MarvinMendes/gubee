package com.gubee.stock.domain.port.out;

public interface ProcessedEventRepository {

    /**
     * Atomically marks the event as processed.
     *
     * @return {@code true} when the event was newly marked; {@code false} when
     *         it had already been processed (duplicate).
     */
    boolean markIfAbsent(String eventId);
}
