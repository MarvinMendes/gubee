CREATE TABLE stock_balance (
    account_id          VARCHAR(64)   NOT NULL,
    sku                 VARCHAR(128)  NOT NULL,
    available_quantity  INTEGER       NOT NULL DEFAULT 0,
    version             BIGINT        NOT NULL DEFAULT 0,
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_stock_balance PRIMARY KEY (account_id, sku)
);

CREATE TABLE stock_movement (
    id                BIGSERIAL     PRIMARY KEY,
    event_id          VARCHAR(128)  NOT NULL,
    account_id        VARCHAR(64)   NOT NULL,
    sku               VARCHAR(128)  NOT NULL,
    movement_type     VARCHAR(32)   NOT NULL,
    quantity_change   INTEGER       NOT NULL,
    balance_after     INTEGER       NOT NULL,
    source            VARCHAR(64),
    occurred_at       TIMESTAMPTZ   NOT NULL,
    processed_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_stock_movement_account_sku
    ON stock_movement (account_id, sku, occurred_at DESC);

CREATE INDEX idx_stock_movement_event_id
    ON stock_movement (event_id);

CREATE TABLE processed_event (
    event_id       VARCHAR(128)  PRIMARY KEY,
    processed_at   TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);
