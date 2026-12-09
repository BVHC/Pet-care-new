-- =============================================================================
-- 03-ai-reco-enrichment.sql
-- Idempotent enrichment script for petcare_seed:
--   Part A: Insert ai_item_profiles for the 74 active non-prescription GOODS
--           products that were missing profiles (species, age, weight, repeat
--           interval, edible, ingredients_verified, ingredient_tags).
--   Part B: Insert 20 historical PAID demo orders (5 combos x 4 orders)
--           within the last 30 days so co-purchase signals (minSupport >= 3)
--           work across both DOG and CAT products.
-- =============================================================================

BEGIN;

-- Part A: ai_item_profiles (updated_by = 2: SUPER_MANAGER)
INSERT INTO ai_item_profiles (
    product_id, species, min_age_weeks, max_age_weeks,
    min_weight_kg, max_weight_kg, breed_keywords,
    repeat_interval_days, updated_by, created_at, updated_at,
    edible, ingredients_verified, ingredient_tags
)
SELECT v.product_id, v.species, v.min_age_weeks, v.max_age_weeks,
       v.min_weight_kg, v.max_weight_kg, v.breed_keywords,
       v.repeat_interval_days, 2, now(), now(),
       v.edible, v.ingredients_verified, v.ingredient_tags
FROM (VALUES
    -- Thức ăn mèo (44-46)
    (44::bigint, 'CAT'::varchar,  52::smallint, NULL::smallint, NULL::numeric(6,2), NULL::numeric(6,2), '{}'::varchar[], 45::smallint, true,  true,  ARRAY['FISH']::varchar[]),
    (45,         'CAT',           52,           NULL,           NULL,               NULL,               '{}',            45,           true,  true,  ARRAY['FISH']::varchar[]),
    (46,         'CAT',           52,           NULL,           NULL,               NULL,               '{}',            45,           true,  true,  ARRAY['CHICKEN','CORN','WHEAT']::varchar[]),

    -- Bánh thưởng & snack (47-58, 137)
    (47,         'DOG',           NULL,         NULL,           NULL,               10.00,              '{}',            14,           true,  true,  ARRAY['WHEAT','CORN']::varchar[]),
    (48,         'DOG',           NULL,         NULL,           10.00,              25.00,              '{}',            14,           true,  true,  ARRAY['WHEAT','CORN']::varchar[]),
    (49,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            21,           true,  true,  ARRAY['FISH']::varchar[]),
    (50,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            14,           true,  true,  ARRAY['CHICKEN']::varchar[]),
    (51,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            14,           true,  true,  ARRAY['FISH']::varchar[]),
    (52,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            21,           true,  true,  ARRAY['CHICKEN']::varchar[]),
    (53,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            21,           true,  true,  ARRAY['BEEF']::varchar[]),
    (54,         'DOG',           NULL,         NULL,           NULL,               10.00,              '{}',            21,           true,  true,  ARRAY['BEEF']::varchar[]),
    (55,         'DOG',           NULL,         NULL,           10.00,              25.00,              '{}',            21,           true,  true,  ARRAY['BEEF']::varchar[]),
    (56,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            21,           true,  true,  ARRAY['FISH']::varchar[]),
    (57,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            21,           true,  true,  ARRAY['WHEAT']::varchar[]),
    (58,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            21,           true,  true,  ARRAY['WHEAT']::varchar[]),
    (137,        NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            30,           true,  false, '{}'::varchar[]),

    -- Đồ chơi (59-70)
    (59,         NULL,            NULL,         NULL,           NULL,               10.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (60,         'DOG',           NULL,         NULL,           8.00,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (61,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (62,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (63,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (64,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (65,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (66,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (67,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (68,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (69,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            90,           false, false, '{}'::varchar[]),
    (70,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),

    -- Vệ sinh & chăm sóc (71-86)
    (71,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            60,           false, false, '{}'::varchar[]),
    (72,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            60,           false, false, '{}'::varchar[]),
    (73,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            60,           false, false, '{}'::varchar[]),
    (74,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            60,           false, false, '{}'::varchar[]),
    (75,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            30,           false, false, '{}'::varchar[]),
    (76,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            60,           false, false, '{}'::varchar[]),
    (77,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            60,           false, false, '{}'::varchar[]),
    (78,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            90,           false, false, '{}'::varchar[]),
    (79,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            45,           false, false, '{}'::varchar[]),
    (80,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            30,           false, false, '{}'::varchar[]),
    (81,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            30,           false, false, '{}'::varchar[]),
    (82,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            30,           false, false, '{}'::varchar[]),
    (83,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            45,           false, false, '{}'::varchar[]),
    (84,         'DOG',           NULL,         NULL,           NULL,               NULL,               '{}',            30,           false, false, '{}'::varchar[]),
    (85,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (86,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),

    -- Phụ kiện & Ổ nằm & vận chuyển (87-107, 136)
    (87,         'DOG',           NULL,         NULL,           8.00,               20.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (88,         'DOG',           NULL,         NULL,           20.00,              NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (89,         'DOG',           NULL,         NULL,           8.00,               25.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (90,         NULL,            NULL,         NULL,           NULL,               8.00,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (91,         'DOG',           NULL,         NULL,           8.00,               20.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (92,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (93,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (94,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (95,         'DOG',           NULL,         NULL,           NULL,               8.00,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (96,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (97,         'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (98,         NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (99,         'DOG',           NULL,         NULL,           8.00,               25.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (100,        NULL,            NULL,         NULL,           NULL,               15.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (101,        'DOG',           NULL,         NULL,           15.00,              NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (102,        'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (103,        NULL,            NULL,         NULL,           NULL,               10.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (104,        'CAT',           NULL,         NULL,           NULL,               8.00,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (105,        NULL,            NULL,         NULL,           NULL,               12.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (106,        'DOG',           NULL,         NULL,           12.00,              30.00,              '{}',            NULL,         false, false, '{}'::varchar[]),
    (107,        NULL,            NULL,         NULL,           NULL,               8.00,               '{}',            NULL,         false, false, '{}'::varchar[]),
    (136,        NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            NULL,         false, false, '{}'::varchar[]),

    -- Thực phẩm chức năng (108-115)
    (108,        NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            60,           true,  true,  ARRAY['FISH']::varchar[]),
    (109,        NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            30,           true,  true,  '{}'::varchar[]),
    (110,        NULL,            52,           NULL,           NULL,               NULL,               '{}',            60,           true,  true,  '{}'::varchar[]),
    (111,        NULL,            NULL,         NULL,           NULL,               NULL,               '{}',            60,           true,  true,  ARRAY['FISH']::varchar[]),
    (112,        'DOG',           NULL,         52,             NULL,               NULL,               '{}',            30,           true,  true,  ARRAY['DAIRY']::varchar[]),
    (113,        'CAT',           NULL,         52,             NULL,               NULL,               '{}',            30,           true,  true,  ARRAY['DAIRY']::varchar[]),
    (114,        'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            45,           true,  true,  '{}'::varchar[]),
    (115,        'CAT',           NULL,         NULL,           NULL,               NULL,               '{}',            45,           true,  true,  '{}'::varchar[])
) AS v(product_id, species, min_age_weeks, max_age_weeks, min_weight_kg, max_weight_kg, breed_keywords,
       repeat_interval_days, edible, ingredients_verified, ingredient_tags)
JOIN products p ON p.id = v.product_id
ON CONFLICT (product_id) WHERE product_id IS NOT NULL DO NOTHING;

-- Part B: 20 historical PAID demo orders (5 combos x 4 orders each)
DO $$
DECLARE
    combos CONSTANT bigint[][] := ARRAY[
        ARRAY[1::bigint, 47::bigint, 71::bigint],   -- Combo 1: Dog Adult
        ARRAY[15::bigint, 53::bigint, 85::bigint],  -- Combo 2: Dog Beef
        ARRAY[9::bigint, 112::bigint, 84::bigint],  -- Combo 3: Puppy
        ARRAY[46::bigint, 80::bigint, 51::bigint],  -- Combo 4: Cat Adult
        ARRAY[2::bigint, 69::bigint, 65::bigint]    -- Combo 5: Cat Fun
    ];
    c_idx integer;
    r_idx integer;
    seq_no integer := 0;
    v_code varchar;
    v_cust_id bigint;
    v_order_id bigint;
    v_paid_at timestamptz;
    v_total bigint;
    p_id bigint;
    p_name varchar;
    p_price bigint;
BEGIN
    FOR c_idx IN 1..array_length(combos, 1) LOOP
        FOR r_idx IN 1..4 LOOP
            seq_no := seq_no + 1;
            v_code := 'DH-RECO-CO-' || lpad(seq_no::text, 3, '0');

            IF EXISTS (SELECT 1 FROM orders WHERE code = v_code) THEN
                CONTINUE;
            END IF;

            v_cust_id := ((seq_no - 1) % 8) + 1;
            v_paid_at := now() - ((10 + seq_no) * interval '1 day');

            SELECT COALESCE(SUM(p.price), 0) INTO v_total
            FROM products p
            WHERE p.id = ANY(combos[c_idx][1:3]);

            INSERT INTO orders (
                code, source, customer_id, branch_id, visit_id, boarding_booking_id,
                payment_id, status, total_amount, created_by, pending_at, paid_at,
                created_at, updated_at, version
            ) VALUES (
                v_code, 'ONLINE', v_cust_id, 1, NULL, NULL,
                NULL, 'PAID', v_total, 2, v_paid_at - interval '10 minutes', v_paid_at,
                v_paid_at - interval '15 minutes', v_paid_at, 0
            )
            RETURNING id INTO v_order_id;

            FOREACH p_id IN ARRAY combos[c_idx][1:3] LOOP
                SELECT name, price INTO p_name, p_price FROM products WHERE id = p_id;
                INSERT INTO order_lines (
                    order_id, line_type, service_id, product_id, description,
                    quantity, unit_price, line_total, is_auto_generated,
                    added_by, owner_account_id, created_at, updated_at
                ) VALUES (
                    v_order_id, 'GOODS', NULL, p_id, p_name,
                    1, p_price, p_price, false,
                    2, 2, v_paid_at - interval '15 minutes', v_paid_at
                );
            END LOOP;
        END LOOP;
    END LOOP;
END $$;

COMMIT;

