package com.gubee.stock.domain.model;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Per-order aggregate identified by {@code (marketplace, accountId, externalOrderId)}.
 *
 * <p>State machine: {@code NONE -> CREATED -> CANCELLED}.
 * A {@link Status#PENDING_CANCEL} state captures the "cancel arrived before
 * create" scenario (5.3 - out-of-order). When the matching CREATED later
 * arrives, the deferred compensation is applied atomically so the master
 * balance stays consistent.
 */
public final class OrderState {

    public enum Status {
        CREATED,
        CANCELLED,
        PENDING_CANCEL
    }

    private final String marketplace;
    private final String accountId;
    private final String externalOrderId;
    private String sku;
    private int quantity;
    private Status status;
    private int pendingQuantity;
    private long version;
    private OffsetDateTime updatedAt;

    public OrderState(String marketplace,
                      String accountId,
                      String externalOrderId,
                      String sku,
                      int quantity,
                      Status status,
                      int pendingQuantity,
                      long version,
                      OffsetDateTime updatedAt) {
        this.marketplace = Objects.requireNonNull(marketplace, "marketplace");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.externalOrderId = Objects.requireNonNull(externalOrderId, "externalOrderId");
        this.sku = sku;
        this.quantity = quantity;
        this.status = Objects.requireNonNull(status, "status");
        this.pendingQuantity = pendingQuantity;
        this.version = version;
        this.updatedAt = updatedAt;
    }

    public static OrderState created(String marketplace, String accountId, String externalOrderId,
                                     String sku, int quantity, OffsetDateTime when) {
        return new OrderState(marketplace, accountId, externalOrderId, sku, quantity,
                Status.CREATED, 0, 0L, when);
    }

    public static OrderState pendingCancel(String marketplace, String accountId, String externalOrderId,
                                           String sku, int pendingQuantity, OffsetDateTime when) {
        return new OrderState(marketplace, accountId, externalOrderId, sku, 0,
                Status.PENDING_CANCEL, pendingQuantity, 0L, when);
    }

    public void transitionToCancelled(OffsetDateTime when) {
        this.status = Status.CANCELLED;
        this.updatedAt = when;
    }

    public void transitionToCreatedThenCancelled(String sku, int quantity, OffsetDateTime when) {
        this.sku = sku;
        this.quantity = quantity;
        this.status = Status.CANCELLED;
        this.pendingQuantity = 0;
        this.updatedAt = when;
    }

    public String marketplace() {
        return marketplace;
    }

    public String accountId() {
        return accountId;
    }

    public String externalOrderId() {
        return externalOrderId;
    }

    public String sku() {
        return sku;
    }

    public int quantity() {
        return quantity;
    }

    public Status status() {
        return status;
    }

    public int pendingQuantity() {
        return pendingQuantity;
    }

    public long version() {
        return version;
    }

    public OffsetDateTime updatedAt() {
        return updatedAt;
    }
}
