package com.gubee.stock.domain.model;

/**
 * Audit-trail classification for every persisted {@link StockMovement}.
 *
 * <p>Master-balance movers: {@link #ORDER_CREATED}, {@link #ORDER_CANCELLED},
 * {@link #STOCK_ADJUSTED_SET} and {@link #DEFERRED_COMPENSATION}.
 *
 * <p>Marketplace-projection movers: {@link #STOCK_SYNC_SENT} and
 * {@link #MARKETPLACE_STOCK_RESTORED}.
 *
 * <p>Pure audit markers (no balance change): {@link #LOGICAL_DUPLICATE}
 * and {@link #PENDING_CANCEL_DEFERRED}.
 */
public enum MovementType {
    ORDER_CREATED,
    ORDER_CANCELLED,
    STOCK_ADJUSTED_SET,
    STOCK_SYNC_SENT,
    MARKETPLACE_STOCK_RESTORED,
    LOGICAL_DUPLICATE,
    PENDING_CANCEL_DEFERRED,
    DEFERRED_COMPENSATION
}
