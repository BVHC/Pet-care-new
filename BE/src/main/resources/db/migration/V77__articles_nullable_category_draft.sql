-- UC80 (articlex-v1): bác sĩ được lưu bản nháp khi chưa chọn chuyên mục; bắt buộc có chuyên mục khi gửi duyệt / xuất bản.
ALTER TABLE articles ALTER COLUMN category_id DROP NOT NULL;
ALTER TABLE articles ADD CONSTRAINT ck_articles_category_when_not_draft
    CHECK (status = 'DRAFT' OR category_id IS NOT NULL);

