package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.OrderState;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;

@Entity
@Table(name = "order_state")
public class OrderStateEntity {

    @EmbeddedId
    private OrderStateId id;

    @Column(name = "sku", length = 128)
    private String sku;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private OrderState.Status status;

    @Column(name = "pending_quantity", nullable = false)
    private int pendingQuantity;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected OrderStateEntity() {
    }

    public OrderStateEntity(OrderStateId id) {
        this.id = id;
    }

    public static OrderStateEntity fromDomain(OrderState orderState) {
        OrderStateEntity entity = new OrderStateEntity(
                new OrderStateId(orderState.marketplace(), orderState.accountId(), orderState.externalOrderId())
        );
        entity.applyFromDomain(orderState);
        return entity;
    }

    public void applyFromDomain(OrderState orderState) {
        this.sku = orderState.sku();
        this.quantity = orderState.quantity();
        this.status = orderState.status();
        this.pendingQuantity = orderState.pendingQuantity();
        this.updatedAt = orderState.updatedAt();
    }

    public OrderState toDomain() {
        return new OrderState(
                id.getMarketplace(),
                id.getAccountId(),
                id.getExternalOrderId(),
                sku,
                quantity,
                status,
                pendingQuantity,
                version,
                updatedAt
        );
    }

    @PrePersist
    @PreUpdate
    void touch() {
        if (updatedAt == null) {
            updatedAt = OffsetDateTime.now();
        }
    }

    public OrderStateId getId() {
        return id;
    }
}
