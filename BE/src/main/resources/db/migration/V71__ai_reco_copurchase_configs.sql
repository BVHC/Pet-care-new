-- =============================================================================
-- V71 — AI v2 S6 (T99, docs/adr/0169, BR-AI-40): 2 tham số [CFG] cho thành phần mua kèm (co-purchase).
-- =============================================================================

INSERT INTO system_configs (key, value, value_type, min_value, max_value, unit, description) VALUES
('ai.reco.copurchase_min_support', '3',   'INT',     '1', '50',  'đơn',      'Số đơn PAID chung tối thiểu để tính thành phần mua kèm của sản phẩm (BR-AI-40)'),
('ai.reco.weight_copurchase',      '0.2', 'DECIMAL', '0', '0.5', 'trọng số', 'Trọng số thành phần mua kèm C của nhóm sản phẩm khi có cặp đạt ngưỡng hỗ trợ (BR-AI-40)');

