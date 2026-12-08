-- =============================================================================
-- V72 — Hỏi mô hình xác nhận từ khóa cấp cứu và rủi ro y khoa (docs/adr/0171):
--
--   * Công tắc [CFG] ai.chat.guard_llm_check_enabled (BOOL, mặc định 'true', đọc mỗi lượt trúng từ khóa)
--     dùng cho cả POST /public/ai/chat và POST /me/ai/chat. Rủi ro y khoa chỉ kiểm khi kiến thức chung bật.
--   * Lỗi mô hình thì giữ kết quả chặn. Tắt ('false') qua PUT /api/system-configs/ai.chat.guard_llm_check_enabled
--     thì dùng luật từ khóa như cũ. min / max của BOOL không được dùng (như V52).
-- =============================================================================

INSERT INTO system_configs (key, value, value_type, min_value, max_value, unit, description) VALUES
('ai.chat.guard_llm_check_enabled', 'true', 'BOOL', 'false', 'true', 'bật/tắt',
 'Khi câu hỏi trúng từ khóa cấp cứu hoặc rủi ro y khoa, chatbot hỏi mô hình AI xác nhận trước khi chặn (docs/adr/0171); tắt thì dùng luật từ khóa như cũ');
