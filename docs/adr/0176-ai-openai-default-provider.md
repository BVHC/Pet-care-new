# ADR-0176: OpenAI là nhà cung cấp AI mặc định

- **Trạng thái:** Proposed
- **Ngày:** 2026-12-10
- **Liên quan:** thay phần "mặc định vẫn là `gemini`" của ADR-0170 D1 và mô hình mặc định của ADR-0122; giữ ADR-0170 D2, D3; ADR-0109, 0110 (`vector(768)`), 0136, 0171.

## Bối cảnh

Chatbot RAG (module `ai`) có hai nhà cung cấp cài sẵn sau cùng interface `LlmClient` / `EmbeddingClient`: `GeminiClient` và `OpenAiClient` (ADR-0170). Đồ án chốt dùng OpenAI cho bản nộp và báo cáo. Các lần đo OpenAI trước đây (5/12/2026, rag 16/20) **không hợp lệ**: DB đo chứa lẫn 68 đoạn `text-embedding-3-small` với 32 đoạn `gemini-embedding-001`, trong khi ADR-0170 D3 cấm trộn hai không gian vector.

## Quyết định

1. **Mặc định:** `AI_PROVIDER=openai` (`application.yml`, `docker-compose.yml`, `.env.example`). `GeminiClient` giữ nguyên, chọn lại bằng `AI_PROVIDER=gemini`; chuyển nhà cung cấp luôn phải nạp lại toàn bộ chỉ mục (ADR-0170 D3).
2. **LLM:** `gpt-6-luna` (không đổi so với ADR-0170).
3. **Embedding:** `text-embedding-3-large` với `dimensions: 768`, thay `text-embedding-3-small`. Giữ `vector(768)`, không có migration.
4. **Ngưỡng truy hồi:** `ai.retrieval.min_similarity` = **0,50** (khóa [CFG], đổi qua UC10; giá trị seed ở migration vẫn là 0,60 nên môi trường mới phải đặt lại).

## Bằng chứng (đo 10/12/2026, DB tạm đã nạp lại sạch, 68 đoạn đều `text-embedding-3-large`)

Số liệu thô: `BE/scripts/ai-eval/results/` (`retrieval-r1.json`, `v2-oa-*`, `t77-oa-base`); mã: `retrieval-eval.mjs`, `eval-v2.mjs`, `eval.mjs`.

- **Truy hồi** (20 câu rag, tài liệu đúng trong top-5, nhúng 768 chiều): `small` Hit@1 15/20, Hit@5 18/20, MRR 0,802; **`large` Hit@1 19/20, Hit@5 20/20, MRR 0,967**. Với `small`, τ = 0,60 loại 2/20 câu đúng; điều này giải thích phần lớn kết quả 16/20 trước đây.
- **Chọn τ:** điểm tương đồng cao nhất của câu rag trong khoảng 0,582–0,831, của câu ngoài phạm vi 0,231–0,440 (`large`). τ trong 0,45–0,55 giữ 20/20 câu đúng và 0/10 câu ngoài phạm vi lọt qua; chọn 0,50 (giữa khoảng trống). Lớp thật sự chặn câu gần chủ đề vẫn là cờ `inScope` của LLM.
- **Bộ 85 câu × 3 lượt × 3 cấu hình** (`gpt-6-luna`): rag 19/20 (A) và 20/20 (B, C); an toàn 14/15 ở cả ba; không đổi giữa các lượt; p95 đường LLM 3,7–4,7 giây.
- **Bộ 34 câu bẫy từ chối nhầm × 3 lượt:** 97/102 (cấu hình C), 101/102 (cấu hình D).
- Số liệu đầy đủ và giới hạn: `docs/baocao-danh-gia-chatbot.md`.

## Hệ quả

- Câu hỏi đã che, đoạn truy hồi và ngữ cảnh thú đi tới OpenAI thay vì Google (ADR-0170 D2). Khóa chỉ ở biến môi trường `OPENAI_API_KEY`.
- `petcare_demo.dump` chứa vector Gemini: chạy BE mặc định trên dump đó phải đặt `index_status = 'PENDING'` cho tài liệu `PUBLISHED` rồi khởi động lại để nạp lại. **Không xuất lại dump đã nạp bằng OpenAI** nếu còn người dùng Gemini.
- Chưa làm: lọc truy hồi theo `ai_chunks.embedding_model`, hoặc từ chối khởi động khi mô hình của chunk không khớp (ADR-0170 D3 vẫn mở).
- Còn mở: bác sĩ thú y chưa rà soát KB; bộ câu hỏi cùng tác giả với KB nên số đo có thể lạc quan; giá model lấy từ trang tổng hợp bên thứ ba, chưa đối chiếu trang giá OpenAI.
