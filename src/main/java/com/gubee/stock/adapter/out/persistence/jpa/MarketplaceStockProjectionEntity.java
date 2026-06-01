package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.MarketplaceStockProjection;
import com.gubee.stock.domain.model.MovementType;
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
@Table(name = "marketplace_stock_projection")
public class MarketplaceStockProjectionEntity {

    @EmbeddedId
    private MarketplaceStockProjectionId id;

    @Column(name = "quantity_synced", nullable = false)
    private int quantitySynced;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_event_type", length = 48)
    private MovementType lastEventType;

    @Column(name = "last_event_at")
    private OffsetDateTime lastEventAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected MarketplaceStockProjectionEntity() {
    }

    public MarketplaceStockProjectionEntity(MarketplaceStockProjectionId id) {
        this.id = id;
    }

    public static MarketplaceStockProjectionEntity fromDomain(MarketplaceStockProjection projection) {
        MarketplaceStockProjectionEntity entity = new MarketplaceStockProjectionEntity(
                new MarketplaceStockProjectionId(projection.accountId(), projection.sku(), projection.marketplace())
        );
        entity.quantitySynced = projection.quantitySynced();
        entity.lastEventType = projection.lastEventType();
        entity.lastEventAt = projection.lastEventAt();
        return entity;
    }

    public void applyFromDomain(MarketplaceStockProjection projection) {
        this.quantitySynced = projection.quantitySynced();
        this.lastEventType = projection.lastEventType();
        this.lastEventAt = projection.lastEventAt();
    }

    public MarketplaceStockProjection toDomain() {
        return new MarketplaceStockProjection(
                id.getAccountId(),
                id.getSku(),
                id.getMarketplace(),
                quantitySynced,
                lastEventType,
                lastEventAt,
                version
        );
    }

    @PrePersist
    @PreUpdate
    void touch() {
        if (updatedAt == null) {
            updatedAt = OffsetDateTime.now();
        } else {
            updatedAt = OffsetDateTime.now();
        }
    }

    public MarketplaceStockProjectionId getId() {
        return id;
    }
}
