# ADR-0170: Tùy chọn nhà cung cấp OpenAI cho module AI

- **Trạng thái:** Proposed
- **Ngày:** 2026-12-05
- **Tác giả:** FE-1 / module `ai`
- **Liên quan:** ADR-0109, 0110 (V34 `vector(768)`), 0122, 0130 (ST22), 0135; `BE/scripts/ai-eval/eval-v2.mjs`; `BE/scripts/demo-db/README.md`.

## Bối cảnh

Một thành viên không có khóa Gemini (gói free bị giới hạn tần suất) nhưng có credit OpenAI. Cần chạy eval-v2 để đo chatbot từ chối quá mức và so sánh mô hình, trong khi các thành viên dùng Gemini tiếp tục làm việc như cũ. Lời nhắc đã được tinh chỉnh trên Gemini: hành vi của OpenAI cần **đo**, không mặc định là tương đương.

## Quyết định

### D1. Chọn nhà cung cấp bằng môi trường

- `AI_PROVIDER=openai` chọn `OpenAiClient`, cài cả `LlmClient` và `EmbeddingClient`, thay cho `GeminiClient`. Mặc định vẫn là `gemini`; người dùng Gemini không cần đổi cấu hình.
- Cấu hình OpenAI dưới `app.ai.openai`: `OPENAI_API_KEY`, `OPENAI_LLM_MODEL` (mặc định `gpt-6-luna`), `OPENAI_EMBEDDING_MODEL` (mặc định `text-embedding-3-small`). Khóa chỉ ở biến môi trường, không ghi vào file hay log.
- Chọn `gpt-6-luna` là mô hình chat rẻ nhất cùng lớp với `gemini-3.1-flash-lite`, giá $0,10 / $0,50 cho một triệu token vào / ra; có thể chạy thêm `gpt-6.1-terra` để so sánh. `text-embedding-3-small` giá $0,02 / triệu token; gửi `dimensions: 768` để giữ `vector(768)` của V34, không cần migration. Giá là cơ sở chọn tại thời điểm quyết định, cần kiểm lại khi đo chi phí.

### D2. Hợp đồng gọi và dữ liệu

- Chat dùng Responses API với structured output theo JSON schema nghiêm ngặt, cùng ba hình dạng đầu ra như Gemini; không gửi `temperature`, không dùng tool / function calling như hiện nay.
- Không đổi `ChatService`, lời nhắc hay các guard. Đo eval-v2 trên từng mô hình trước khi kết luận về từ chối quá mức hoặc chất lượng.
- Khi chọn OpenAI, câu hỏi đã che, các đoạn truy hồi, tối đa ba câu hỏi trước và khối ngữ cảnh thú (chỉ khi `ai.chat.pet_context_enabled` bật) được gửi tới OpenAI thay vì Google. Che PII và bỏ tên thú giữ nguyên.

### D3. Không trộn không gian embedding

**Vector Gemini và OpenAI không so sánh được.** `ChunkRetriever` chưa lọc theo `ai_chunks.embedding_model`; DB chứa lẫn hai loại sẽ trả kết quả truy hồi sai một cách âm thầm dù cùng 768 chiều.

Mỗi lần chuyển DB sang OpenAI phải nạp lại **toàn bộ** chỉ mục một lần: chạy BE với `AI_PROVIDER=openai`, đặt lại trạng thái tài liệu đã xuất bản rồi khởi động lại BE:

```sql
UPDATE ai_documents SET index_status = 'PENDING' WHERE status = 'PUBLISHED';
```

ST22 `KnowledgeIndexJob` lấy các dòng `index_status <> 'INDEXED'` khi khởi động (`AiDocumentRepository`, khoảng dòng 77); bước swap xóa các chunk cũ. Chuyển ngược về Gemini cũng làm tương tự với BE chạy Gemini. Chờ nạp lại hoàn tất trước khi tin kết quả truy hồi; nếu nạp lỗi, chunk cũ có thể còn lại.

**Không bao giờ xuất DB đã lập chỉ mục bằng OpenAI đè lên `BE/scripts/demo-db/petcare_demo.dump`:** đồng đội dùng Gemini sẽ nhận kết quả truy hồi sai âm thầm. Có thể gia cố sau bằng lọc truy hồi theo `embedding_model` hoặc từ chối khởi động khi mô hình của chunk không khớp; ADR này chưa làm các việc đó.

## Phương án khác

- **NVIDIA NeMo Guardrails / Python sidecar:** chưa cần cho việc đổi nhà cung cấp, không thêm lúc này.
- **OpenAI chỉ cho chat, Gemini cho embedding:** không giải quyết được nhu cầu của thành viên không có khóa Gemini.

## Hệ quả

- Gemini vẫn là mặc định; chọn OpenAI phát sinh chi phí theo mức dùng và cần đo chất lượng thực tế bằng eval-v2, kể cả lần so sánh `gpt-6.1-terra` nếu thực hiện.
- Chuyển nhà cung cấp có bước vận hành nạp lại chỉ mục bắt buộc; cùng số chiều không đảm bảo cùng không gian vector. Không có migration hay thay đổi hợp đồng chat trong quyết định này.
