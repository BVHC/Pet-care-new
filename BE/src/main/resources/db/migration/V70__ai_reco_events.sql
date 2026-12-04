-- =============================================================================
-- V70 — AI v2 S4 (T97, docs/adr/0167, BR-AI-38, ST25): nhật ký sự kiện gợi ý và 2 tham số [CFG].
--
--   * ai_reco_events là bảng LOG (chỉ có created_at, không updated_at). Không đặt FK tới customers / pets / items
--     (tương tự audit_logs.actor_account_id) để BR-KH-06 xóa thú chưa giao dịch không bị chặn và không xóa mất số liệu
--     thống kê lịch sử.
--   * SHOWN khử trùng lặp mỗi ngày giờ VN theo (pet_id, item_type, item_id, event_date).
--   * Tham số [CFG]: ai.reco.dismiss_days (90), ai.reco.event_retention_days (365).
-- =============================================================================

CREATE TABLE ai_reco_events (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id       BIGINT        NOT NULL CONSTRAINT ck_ai_reco_events_customer_id CHECK (customer_id > 0),
    pet_id            BIGINT        NOT NULL CONSTRAINT ck_ai_reco_events_pet_id CHECK (pet_id > 0),
    reco_group        VARCHAR(30)   NOT NULL CONSTRAINT ck_ai_reco_events_reco_group CHECK (reco_group IN ('GROOMING', 'BOARDING', 'PRODUCT')),
    item_type         VARCHAR(30)   NOT NULL CONSTRAINT ck_ai_reco_events_item_type CHECK (item_type IN ('SERVICE', 'PRODUCT')),
    item_id           BIGINT        NOT NULL CONSTRAINT ck_ai_reco_events_item_id CHECK (item_id > 0),
    event_type        VARCHAR(30)   NOT NULL CONSTRAINT ck_ai_reco_events_event_type CHECK (event_type IN ('SHOWN', 'CLICKED', 'DISMISSED', 'ADDED_TO_CART')),
    event_date        DATE          NOT NULL,
    score             NUMERIC(5, 1) CONSTRAINT ck_ai_reco_events_score CHECK (score IS NULL OR (score >= 0 AND score <= 100)),
    reason_codes      JSONB         NOT NULL DEFAULT '[]'::jsonb CONSTRAINT ck_ai_reco_events_reasons_array CHECK (jsonb_typeof(reason_codes) = 'array'),
    algorithm_version VARCHAR(30)   NOT NULL CONSTRAINT ck_ai_reco_events_algo_nonblank CHECK (btrim(algorithm_version) <> ''),
    weights           JSONB         NOT NULL DEFAULT '{}'::jsonb CONSTRAINT ck_ai_reco_events_weights_obj CHECK (jsonb_typeof(weights) = 'object'),
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_ai_reco_events_group_item_type CHECK ((item_type = 'PRODUCT') = (reco_group = 'PRODUCT')),
    CONSTRAINT ck_ai_reco_events_cart_product_only CHECK (event_type <> 'ADDED_TO_CART' OR item_type = 'PRODUCT')
);

CREATE UNIQUE INDEX ux_ai_reco_events_shown_daily
    ON ai_reco_events (pet_id, item_type, item_id, event_date)
    WHERE event_type = 'SHOWN';

CREATE INDEX ix_ai_reco_events_pet_dismissed
    ON ai_reco_events (pet_id, created_at)
    WHERE event_type = 'DISMISSED';

CREATE INDEX ix_ai_reco_events_created_at
    ON ai_reco_events (created_at, id);

INSERT INTO system_configs (key, value, value_type, min_value, max_value, unit, description) VALUES
('ai.reco.dismiss_days',         '90',  'INT', '1',  '365', 'ngày', 'Số ngày ẩn một mục gợi ý sau khi khách bấm Không phù hợp cho thú cưng đó (BR-AI-38)'),
('ai.reco.event_retention_days', '365', 'INT', '30', '730', 'ngày', 'Số ngày giữ sự kiện gợi ý trước khi ST25 xóa (BR-AI-38)');

