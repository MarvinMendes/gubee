package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.StockBalance;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;

@Entity
@Table(name = "stock_balance")
public class StockBalanceEntity {

    @EmbeddedId
    private StockBalanceId id;

    @Column(name = "available_quantity", nullable = false)
    private int availableQuantity;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected StockBalanceEntity() {
    }

    public StockBalanceEntity(StockBalanceId id, int availableQuantity, long version, OffsetDateTime updatedAt) {
        this.id = id;
        this.availableQuantity = availableQuantity;
        this.version = version;
        this.updatedAt = updatedAt;
    }

    public static StockBalanceEntity fromDomain(StockBalance balance) {
        StockBalanceEntity entity = new StockBalanceEntity(
                new StockBalanceId(balance.accountId(), balance.sku()),
                balance.availableQuantity(),
                balance.version(),
                balance.updatedAt()
        );
        return entity;
    }

    public StockBalance toDomain() {
        return new StockBalance(id.getAccountId(), id.getSku(), availableQuantity, version, updatedAt);
    }

    @PrePersist
    @PreUpdate
    void touch() {
        if (updatedAt == null) {
            updatedAt = OffsetDateTime.now();
        }
    }

    public StockBalanceId getId() {
        return id;
    }

    public int getAvailableQuantity() {
        return availableQuantity;
    }

    public void setAvailableQuantity(int availableQuantity) {
        this.availableQuantity = availableQuantity;
    }

    public long getVersion() {
        return version;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
