-- Partial indexes that keep the inconsistencies endpoint cheap as the
-- audit/state tables grow. We only need to scan rows that ARE anomalies,
-- so a partial index is dramatically smaller than a full one and Postgres
-- will use it for the WHERE clauses issued by JPA.

CREATE INDEX idx_stock_movement_flagged
    ON stock_movement (account_id, sku, occurred_at DESC)
    WHERE flags IS NOT NULL;

CREATE INDEX idx_order_state_pending
    ON order_state (account_id, sku, updated_at DESC)
    WHERE status = 'PENDING_CANCEL';
