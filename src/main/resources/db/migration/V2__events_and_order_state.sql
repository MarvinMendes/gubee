-- Adds marketplace projection, per-order state machine and audit columns
-- required to handle the full event vocabulary (Sec. 4) and business rules
-- (Sec. 5) of the challenge.

ALTER TABLE stock_movement
    ADD COLUMN marketplace VARCHAR(64),
    ADD COLUMN flags       VARCHAR(64);

CREATE INDEX idx_stock_movement_marketplace
    ON stock_movement (account_id, sku, marketplace, occurred_at DESC);

CREATE TABLE marketplace_stock_projection (
    account_id       VARCHAR(64)   NOT NULL,
    sku              VARCHAR(128)  NOT NULL,
    marketplace      VARCHAR(64)   NOT NULL,
    quantity_synced  INTEGER       NOT NULL DEFAULT 0,
    last_event_type  VARCHAR(48),
    last_event_at    TIMESTAMPTZ,
    version          BIGINT        NOT NULL DEFAULT 0,
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_marketplace_stock_projection PRIMARY KEY (account_id, sku, marketplace)
);

CREATE INDEX idx_marketplace_projection_account_sku
    ON marketplace_stock_projection (account_id, sku);

CREATE TABLE order_state (
    marketplace        VARCHAR(64)   NOT NULL,
    account_id         VARCHAR(64)   NOT NULL,
    external_order_id  VARCHAR(128)  NOT NULL,
    sku                VARCHAR(128),
    quantity           INTEGER       NOT NULL DEFAULT 0,
    status             VARCHAR(32)   NOT NULL,
    pending_quantity   INTEGER       NOT NULL DEFAULT 0,
    version            BIGINT        NOT NULL DEFAULT 0,
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_order_state PRIMARY KEY (marketplace, account_id, external_order_id),
    CONSTRAINT chk_order_state_status CHECK (status IN ('CREATED', 'CANCELLED', 'PENDING_CANCEL'))
);

CREATE INDEX idx_order_state_account_sku
    ON order_state (account_id, sku);
