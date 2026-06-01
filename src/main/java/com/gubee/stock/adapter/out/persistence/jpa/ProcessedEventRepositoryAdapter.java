package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.port.out.ProcessedEventRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * Persists a row keyed by {@code event_id} (PRIMARY KEY). A concurrent or
 * replayed event tries to insert the same key, the database rejects it and
 * the outer transaction rolls back - that is how idempotency is enforced
 * even under retries.
 */
@Component
public class ProcessedEventRepositoryAdapter implements ProcessedEventRepository {

    private final ProcessedEventJpaRepository jpa;

    public ProcessedEventRepositoryAdapter(ProcessedEventJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public boolean markIfAbsent(String eventId) {
        if (jpa.existsById(eventId)) {
            return false;
        }
        try {
            jpa.saveAndFlush(new ProcessedEventEntity(eventId, OffsetDateTime.now()));
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            return false;
        }
    }
}
