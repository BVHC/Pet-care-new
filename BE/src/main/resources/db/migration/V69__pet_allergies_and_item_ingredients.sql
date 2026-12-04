-- =============================================================================
-- V69 — Dị ứng của thú cưng + thành phần của sản phẩm (docs/adr/0165-ai-reco-allergy-safety-filter.md; T95, BR-KH-15, BR-AI-36).
--
--   * pet_allergies — PART của Pet, xóa mềm (removed_at / removed_by). Mỗi dị nguyên chỉ một dòng đang hiệu lực cho mỗi thú;
--     đã xóa mềm thì khai lại được. Thêm updated_at vì bảng này không thuộc loại LOG (xóa mềm sửa dòng tại chỗ).
--   * ai_item_profiles — ba cột thành phần: edible (NULL = chưa biết), ingredients_verified, ingredient_tags (tập con của
--     10 dị nguyên). Mặc định "chưa biết", không backfill: sản phẩm chưa có thông tin thành phần bị ẩn với thú có dị ứng.
--   * Mười mã dị nguyên chép từ enum Java customer.api.Allergen (CHECK chỉ dùng ASCII).
--     Thêm / đổi mã sau này thì viết migration mới thay cả hai CHECK và sửa enum; không sửa file này.
-- =============================================================================

CREATE TABLE pet_allergies (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    pet_id      BIGINT       NOT NULL REFERENCES pets (id) ON DELETE RESTRICT,
    allergen    VARCHAR(30)  NOT NULL,
    note        VARCHAR(200),
    recorded_by BIGINT       NOT NULL REFERENCES accounts (id) ON DELETE RESTRICT,
    removed_at  TIMESTAMPTZ,
    removed_by  BIGINT       REFERENCES accounts (id) ON DELETE RESTRICT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_pet_allergies_allergen CHECK (allergen IN ('CHICKEN', 'BEEF', 'PORK', 'FISH', 'LAMB', 'DAIRY', 'EGG',
                                                             'WHEAT', 'CORN', 'SOY')),
    -- Xóa mềm ghi cả thời điểm lẫn người xóa, hoặc không ghi gì.
    CONSTRAINT ck_pet_allergies_removed CHECK ((removed_at IS NULL) = (removed_by IS NULL))
);
-- Một dòng đang hiệu lực cho mỗi (thú, dị nguyên).
CREATE UNIQUE INDEX ux_pet_allergies_active ON pet_allergies (pet_id, allergen) WHERE removed_at IS NULL;
-- Index thường cho kiểm FK khi xóa cứng thú (BR-KH-06): index unique một phần ở trên không dùng được.
CREATE INDEX ix_pet_allergies_pet_id ON pet_allergies (pet_id);
-- Index cho kiểm FK khi xóa tài khoản (ST02).
CREATE INDEX ix_pet_allergies_recorded_by ON pet_allergies (recorded_by);
CREATE INDEX ix_pet_allergies_removed_by ON pet_allergies (removed_by) WHERE removed_by IS NOT NULL;

ALTER TABLE ai_item_profiles
    ADD COLUMN edible               BOOLEAN,
    ADD COLUMN ingredients_verified BOOLEAN       NOT NULL DEFAULT false,
    ADD COLUMN ingredient_tags      VARCHAR(30)[] NOT NULL DEFAULT '{}',
    ADD CONSTRAINT ck_ai_item_profiles_ingredient_tags CHECK (ingredient_tags <@ ARRAY['CHICKEN', 'BEEF', 'PORK', 'FISH',
        'LAMB', 'DAIRY', 'EGG', 'WHEAT', 'CORN', 'SOY']::varchar(30)[]),
    ADD CONSTRAINT ck_ai_item_profiles_service_no_ingredients CHECK (
        service_id IS NULL OR (edible IS NULL AND NOT ingredients_verified AND cardinality(ingredient_tags) = 0));
