-- ============================================================================
-- V1: Baseline schema provided by the "starter" scope: users and products.
-- (Rebuilt here because the assessment is created from scratch.)
-- ============================================================================

CREATE TABLE users (
    id         BIGSERIAL PRIMARY KEY,
    username   VARCHAR(100) NOT NULL UNIQUE,
    password   VARCHAR(255) NOT NULL,
    role       VARCHAR(20)  NOT NULL DEFAULT 'USER',
    enabled    BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE products (
    id     BIGSERIAL PRIMARY KEY,
    name   VARCHAR(255)  NOT NULL,
    price  DECIMAL(12,2) NOT NULL,
    stock  INT           NOT NULL DEFAULT 0,
    active BOOLEAN       NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_products_active ON products(active);
