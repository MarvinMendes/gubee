package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.MovementType;
import com.gubee.stock.domain.model.StockMovement;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "stock_movement")
public class StockMovementEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 128)
    private String eventId;

    @Column(name = "account_id", nullable = false, length = 64)
    private String accountId;

    @Column(name = "sku", nullable = false, length = 128)
    private String sku;

    @Column(name = "marketplace", length = 64)
    private String marketplace;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 32)
    private MovementType movementType;

    @Column(name = "quantity_change", nullable = false)
    private int quantityChange;

    @Column(name = "balance_after", nullable = false)
    private int balanceAfter;

    @Column(name = "source", length = 64)
    private String source;

    @Column(name = "flags", length = 64)
    private String flags;

    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;

    @Column(name = "processed_at", nullable = false)
    private OffsetDateTime processedAt;

    protected StockMovementEntity() {
    }

    public static StockMovementEntity fromDomain(StockMovement movement) {
        StockMovementEntity entity = new StockMovementEntity();
        entity.id = movement.id();
        entity.eventId = movement.eventId();
        entity.accountId = movement.accountId();
        entity.sku = movement.sku();
        entity.marketplace = movement.marketplace();
        entity.movementType = movement.type();
        entity.quantityChange = movement.quantityChange();
        entity.balanceAfter = movement.balanceAfter();
        entity.source = movement.source();
        entity.flags = movement.flags();
        entity.occurredAt = movement.occurredAt();
        entity.processedAt = movement.processedAt() != null ? movement.processedAt() : OffsetDateTime.now();
        return entity;
    }

    public StockMovement toDomain() {
        return new StockMovement(id, eventId, accountId, sku, marketplace, movementType, quantityChange,
                balanceAfter, source, flags, occurredAt, processedAt);
    }

    public Long getId() {
        return id;
    }
}
