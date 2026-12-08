# Module AI (RAG + Gemini) — Implementation Plan v1

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Module `ai` mới trong BE + 2 tab trong FE `/admin/ai` (Cấu hình cho ADMIN, Kho tri thức cho SUPER_MANAGER) + chat mascot trỏ về API thật. Trả lời RAG dựa trên kho tri thức nội bộ qua Gemini REST, có cờ `needsVetVisit` / `emergency`, kèm nguồn, giới hạn tần suất theo IP, API key mã hóa AES-256-GCM bằng khóa chủ trong `.env`.

**Architecture:** Thêm module `com.petcare.module.ai` theo convention 01. LlmClient / VectorIndex là interface; implementation v1 là `GeminiClient` (RestClient) + `InMemoryVectorIndex` (nạp `knowledge_chunks.embedding` lúc `ApplicationReadyEvent`, cosine = tích vô hướng của vector L2-chuẩn hóa). Indexing chạy bằng `AiIndexJob` cron, mỗi tài liệu cắt nhỏ (≤ 1200 ký tự, overlap 150) bằng `TextChunker`, embed bằng `gemini-embedding-001@768`, lưu `REAL[]` đã chuẩn hóa. Chat `POST /api/public/ai/chat` (công khai) → `ChatService` → embed câu hỏi → retrieve topK=5 minScore=0.5 → `PromptBuilder` ghép system prompt (luật cứng nối thêm, không sửa trên UI) + lịch sử ≤ 6 lượt + khối `<tai_lieu>` → `GeminiClient.generateContent` với `responseSchema {answer, needsVetVisit, emergency}`. Rate limit theo IP bằng `ChatRateLimiter` (bộ đếm trong bộ nhớ).

**Tech Stack:**
- BE: Java 21 + Spring Boot 3.5, Spring RestClient (Gemini REST), Flyway V13, JPA/Hibernate, BCrypt (đã có), JUnit 5 + Mockito, Testcontainers (Postgres 17), GreenMail/Spring `RestClient` MockRestServiceServer, `@MockitoSpyBean` cho race test.
- FE: React 18 + Vite + TypeScript, TanStack Query 5, React Router 6, vitest 3 + Testing Library, axios, lucide-react.
- Gemini API: `https://generativelanguage.googleapis.com/v1beta` — `models` (list), `models/{chatModel}:generateContent`, `models/{embeddingModel}:batchEmbedContents` (key qua header `x-goog-api-key`).
- Mã hóa: `AES/GCM/NoPadding`, IV 12 byte, tag 128, AAD cố định `"ai_settings.api_key"`.

**Spec:** `docs/superpowers/specs/2026-10-11-ai-rag-chatbot-design.md`

**Điều kiện tiên quyết** (user xác nhận 14/10):
1. Mạnh duyệt 2 mã lỗi mới + 3 ConfigKey + module `ai` (ADR-0036 sẽ ghi nhận).
2. Migration số V13 (V12 đã dùng cho account lock 12/10, xác nhận BE-2 ngày viết plan).
3. Nhóm duyệt UC90–92 + BR-AI-01..06 (spec mục 14.3 — dùng bản trong spec này làm bản đề xuất).
4. Hiến lấy **API key Gemini đúng format `AIzaSy…` (~39 ký tự)** từ `aistudio.google.com/app/apikey` (tránh tab API keys cũ, tránh `AQ.Ab8R…` — đó không phải REST API key). Sinh khóa chủ: `openssl rand -base64 32` → `AI_KEY_ENCRYPTION_SECRET` trong `.env`.

Mọi lệnh BE chạy trong `BE/`; FE trong `FE/`. Docker phải bật cho `mvn verify`. Dev server FE (`npm run dev`) bật trước khi chạy Playwright.

## Global Constraints

- **Bảo mật:** Không hardcode key, không lưu key trong git, không log key, không đưa key vào response/audit/toString. `OutputCaptureExtension` kiểm tra mọi log.
- **Bảng `ai_settings` chỉ 1 dòng:** Unique partial index `uq_ai_settings_singleton ON ai_settings ((true))`. Khi cập nhật embedding model/dim → set mọi `knowledge_documents.status = 'PROCESSING'` (BR-AI-03) cùng transaction.
- **In-memory vector index:** Nạp toàn bộ `knowledge_chunks.embedding` lúc `ApplicationReadyEvent` (event `ApplicationReadyEvent` listener trong `module/ai/service/InMemoryVectorIndexBootstrap.java`). Khi `AiIndexJob` thay đổi chunks hoặc document bị xóa → gọi `VectorIndex.replaceDocument/removeDocument` **sau commit** (qua `TransactionSynchronizationManager`).
- **Lock order cho `AiIndexJob`:** `FOR UPDATE SKIP LOCKED` trên `knowledge_documents` (id tăng dần) — một instance (ADR-0007). Mỗi document 1 transaction ngắn đọc → embed ngoài transaction → transaction ghi khóa dòng, kiểm `updated_at` chưa đổi.
- **Chat `POST /api/public/ai/chat`:** Công khai, không cần token; `/api/public/**` đã có trong `SecurityConfig.PUBLIC_REQUESTS` (ADR-0005) — không sửa security.
- **ErrorCode mới** (`platform/exception/ErrorCode.java`): `TOO_MANY_REQUESTS(429)`, `SERVICE_UNAVAILABLE(503)`. Cần 2 exception mới trong `platform/exception/`: `RateLimitExceededException` (kế thừa `PlatformException`, errorCode `TOO_MANY_REQUESTS`) và `AiUnavailableException` (kế thừa `PlatformException`, errorCode `SERVICE_UNAVAILABLE`) — đủ tiêu chí 2 convention 04 §4.2 (HTTP status khác default). Cập nhật `docs/convention/backend/04-exception-handling.md` §4.3 (mapping table) + `GlobalExceptionHandlerTest` (2 case mới).
- **ConfigKey mới** (`identity/api/ConfigKey.java`): `AI_CHAT_PER_MINUTE_PER_IP("ai.chat_per_minute_per_ip", INT)` 1..100 default 10, `AI_CHAT_PER_DAY_PER_IP("ai.chat_per_day_per_ip", INT)` 10..10000 default 100, `AI_CHAT_PER_DAY_TOTAL("ai.chat_per_day_total", INT)` 10..100000 default 1000.
- **Migration V13 (1 file `V13__ai_module.sql`):** 3 bảng (`ai_settings`, `knowledge_documents`, `knowledge_chunks`) + seed 1 dòng `ai_settings` (provider='GEMINI', embedding_model='gemini-embedding-001', embedding_dimensions=768, temperature=0.30, retrieval_top_k=5, max_output_tokens=2048, system_prompt='Bạn là trợ lý chăm sóc thú cưng của PetCare. Trả lời ngắn gọn, thân thiện, dễ hiểu về chăm sóc, dinh dưỡng, sơ cứu ban đầu và tiêm phòng cho chó mèo.') + 3 dòng `system_configs` cho 3 ConfigKey mới + partial index `uq_ai_settings_singleton`.
- **Testcontainers:** Migration mới chạy qua `SchemaMigrationIT` (cập nhật `ERD_TABLES` 55→58, `STATE_COLUMNS` thêm `provider`/`category`/`status`). `StateMachineBaseTest` không thay đổi.
- **Audit:** `AI_CONFIG_UPDATED` (PATCH `/ai/config`, before/after không có key), `AI_API_KEY_CHANGED` (PUT `/ai/config/api-key`, chỉ `{provider}`). Không audit tài liệu.
- **Chữ trên UI tiếng Việt; comment theo giọng file xung quanh** (BE: tiếng Việt trong Javadoc rule-id, code EN; FE: tiếng Việt UI, comment theo pattern xung quanh).
- **Commit:** chỉ khi user cho phép, mỗi task 1 commit riêng. Plan mặc định KHÔNG commit (mode=native). Nhánh: tạo `manh/ai-module-v1` từ `dev`, làm việc trên đó.

## Review Focus

1. **Key an toàn:** Mọi response/error/audit/log đều KHÔNG chứa key. `OutputCaptureExtension` bắt log INFO/WARN/ERROR → regex `AIza[A-Za-z0-9_-]{35}|AI_KEY_ENCRYPTION_SECRET|apiKey|mat_khau_tam` (test sẽ fail nếu xuất hiện). Test ở Task 2 (`ApiKeyCipherTest`) + Task 4 (`AiConfigIT`).
2. **Schema migration không vỡ test cũ:** `mvn clean verify` sau V13 phải xanh 100% test cũ (2914 unit + 770 IT) + test mới. Mutation test: xóa `flush()` sau `KnowledgeDocument.status = INDEXED` → 1 IT phải đỏ.
3. **Prompt cứng không lộ:** Bất kỳ thay đổi `system_prompt` trên UI KHÔNG ảnh hưởng luật cứng (chẩn đoán/thuốc/cấp cứu). Test ở Task 3 (`PromptBuilderTest`) — `systemInstruction` phải chứa "không chẩn đoán", "không nêu tên hay liều thuốc", "trả lời tiếng Việt" bất kể input.
4. **Rate limit chia sẻ đúng IP:** 2 IP khác nhau → bộ đếm riêng; reset cuối ngày (theo clock); SUPER_MANAGER gọi 100 lần không cộng vào rate limit (chỉ áp cho public endpoint, admin dùng `#1-9`).
5. **Đổi embedding model = reprocess all:** PATCH `/ai/config` đổi `embeddingModel`/`embeddingDimensions` → set mọi `knowledge_documents.status='PROCESSING'` cùng tx; `AiIndexJob` lần kế tiếp re-embed; `VectorIndex` chỉ trả chunks có `embeddingModel` = `model@dims` hiện tại (filter trong `search()`).
6. **Chat ẩn danh + không log nội dung:** `LogAiChat` chỉ ghi `processingMs`, `usageMetadata`, `chunkCount`, `flags`; KHÔNG ghi `message`, `history`, `answer` (BR-AI-06). Test ở Task 3 (`ChatServiceTest`).

## Trước Task 1

### Chuẩn bị môi trường (làm 1 lần)

```bash
# Từ repo root
cd D:/Do-an/Pet-care-new

# 1. Lấy key thật (phải bắt đầu AIzaSy, ~39 ký tự)
#    Mở https://aistudio.google.com/app/apikey → Create API key in new project
#    KHÔNG lấy từ menu API keys cũ — đó trả format AQ.Ab8R... không dùng được

# 2. Sinh khóa chủ mã hóa
openssl rand -base64 32
# → ví dụ: "kQkz...32-byte-base64..."

# 3. Thêm vào .env (KHÔNG commit)
cat >> .env <<'EOF'
GEMINI_API_KEY=AIzaSyYourRealKeyHere
AI_KEY_ENCRYPTION_SECRET=kQkzYourBase64SecretHere
EOF

# 4. Cập nhật .env.example (template, không có giá trị thật)
cat >> .env.example <<'EOF'
# AI module (RAG + Gemini) — required for /admin/ai + public chat
GEMINI_API_KEY=
AI_KEY_ENCRYPTION_SECRET=
EOF

# 5. Pull code, tạo nhánh
git fetch origin
git checkout dev && git pull
git checkout -b manh/ai-module-v1

# 6. Chạy baseline test
cd BE && mvn clean verify -DskipTests=false
# Expect: BUILD SUCCESS, 2914 unit + 770 IT, 0 errors
```

### Quy ước đặt tên file BE

- Entity: `AiSettings.java`, `KnowledgeDocument.java`, `KnowledgeChunk.java`
- Repository: `AiSettingsRepository.java`, `KnowledgeDocumentRepository.java`, `KnowledgeChunkRepository.java`
- Service: `AiConfigService.java`, `KnowledgeIngestService.java`, `ChatService.java`, `PromptBuilder.java`, `TextChunker.java`, `ChatRateLimiter.java`, `ApiKeyCipher.java`
- External: `service/LlmClient.java` (interface), `service/GeminiClient.java`, `service/VectorIndex.java` (interface), `service/InMemoryVectorIndex.java`, `service/InMemoryVectorIndexBootstrap.java`
- Controller: `controller/AiConfigController.java`, `controller/KnowledgeDocumentController.java`, `controller/PublicChatController.java`
- DTO: `dto/AiConfig.java`, `dto/UpdateAiConfigRequest.java`, `dto/AiModel.java`, `dto/KnowledgeDocumentSummary.java`, `dto/KnowledgeDocument.java`, `dto/CreateKnowledgeDocumentRequest.java`, `dto/ChatRequest.java`, `dto/ChatResponse.java`, `dto/Source.java`
- Exception: `exception/RateLimitExceededException.java`, `exception/AiUnavailableException.java` (trong `platform/exception` — theo convention 04 §4.2)
- Mapper: `mapper/AiConfigMapper.java`, `mapper/KnowledgeDocumentMapper.java`
- Job: `job/AiIndexJob.java`
- Exception riêng module: không tạo (đủ dùng `RateLimitExceededException` + `AiUnavailableException` + `BusinessRuleViolationException(BR-AI-01..06)`).

### Quy ước đặt tên file FE

- `FE/src/shared/api/ai.api.ts` (axios + React Query hooks)
- `FE/src/pages/admin/ai/ConfigTab.tsx`, `KnowledgeTab.tsx` (refactor từ `AdminAIPage.tsx` hiện tại)
- `FE/src/pages/admin/ai/ConfigTab.test.tsx`, `KnowledgeTab.test.tsx`
- `FE/src/shared/api/mock/ai.mock.ts` (mock cho dev local khi BE chưa sẵn sàng)
- Sửa `FE/src/components/customer/InteractiveMascotCompanion.tsx` — thay `getAIResponse` mock bằng `aiApi.chat()`.

---

### Task 1: Nền tảng platform (2 errorCode + 3 ConfigKey + ADR-0036) + exception classes

**Files:**
- Modify: `BE/src/main/java/com/petcare/platform/exception/ErrorCode.java`
- Create: `BE/src/main/java/com/petcare/platform/exception/RateLimitExceededException.java`
- Create: `BE/src/main/java/com/petcare/platform/exception/AiUnavailableException.java`
- Modify: `BE/src/main/java/com/petcare/module/identity/api/ConfigKey.java`
- Create: `BE/src/main/resources/db/migration/V13__ai_module.sql` (chỉ phần system_configs + 3 bảng placeholder; dữ liệu seed ở task sau)
- Modify: `BE/src/test/java/com/petcare/platform/exception/GlobalExceptionHandlerTest.java`
- Create: `docs/adr/0036-ai-module-foundation.md`
- Create: `BE/src/test/java/com/petcare/platform/exception/RateLimitExceededExceptionTest.java`
- Create: `BE/src/test/java/com/petcare/platform/exception/AiUnavailableExceptionTest.java`

**Step 1.1: Viết test exception trước (TDD red)**

`BE/src/test/java/com/petcare/platform/exception/RateLimitExceededExceptionTest.java`:
```java
package com.petcare.platform.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class RateLimitExceededExceptionTest {

    @Test
    void mapsToTooManyRequests429() {
        var ex = new RateLimitExceededException("Bạn đã hỏi quá nhiều. Thử lại sau 1 phút.");
        assertThat(ex.errorCode()).isEqualTo(ErrorCode.TOO_MANY_REQUESTS);
        assertThat(ex.errorCode().status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(ex.getMessage()).contains("Thử lại sau 1 phút");
    }

    @Test
    void isPlatformException() {
        assertThat(new RateLimitExceededException("x")).isInstanceOf(PlatformException.class);
    }
}
```

`BE/src/test/java/com/petcare/platform/exception/AiUnavailableExceptionTest.java` (tương tự, expect `SERVICE_UNAVAILABLE` + 503).

`BE/src/test/java/com/petcare/platform/exception/GlobalExceptionHandlerTest.java` — thêm 2 case:
```java
@Test
void rateLimitExceededMapsTo429() throws Exception {
    var body = writeJson(mapper, new RateLimitExceededException("over limit"));
    mockMvc.perform(post("/test/rate-limit")).andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.errorCode").value("TOO_MANY_REQUESTS"))
        .andExpect(jsonPath("$.message").value("over limit"));
}

@Test
void aiUnavailableMapsTo503() throws Exception {
    var body = writeJson(mapper, new AiUnavailableException("AI chưa sẵn sàng"));
    mockMvc.perform(post("/test/ai-unavailable")).andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.errorCode").value("SERVICE_UNAVAILABLE"))
        .andExpect(jsonPath("$.message").value("AI chưa sẵn sàng"));
}
```

(Pattern dùng test controller trong `src/test/.../platform/exception/` tương tự test cũ — xem `GlobalExceptionHandlerTest.scopeMismatchSubclassHidesAuditDetails` làm mẫu.)

**Step 1.2: Chạy test → đỏ (red)**

```bash
cd BE && mvn test -Dtest='RateLimitExceededExceptionTest,AiUnavailableExceptionTest,GlobalExceptionHandlerTest'
# Expect: compile error (ErrorCode chưa có TOO_MANY_REQUESTS/SERVICE_UNAVAILABLE, chưa có 2 class)
```

**Step 1.3: Thêm ErrorCode + 2 exception + ConfigKey + migration**

`BE/src/main/java/com/petcare/platform/exception/ErrorCode.java` — thêm 2 enum:
```java
TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE);
```

`BE/src/main/java/com/petcare/platform/exception/RateLimitExceededException.java`:
```java
package com.petcare.platform.exception;

/** 429 — BR-AI-05. Convention 04 §4.2 tiêu chí 2 (HTTP status khác default). */
public class RateLimitExceededException extends PlatformException {
    public RateLimitExceededException(String message) { super(message); }
}
```

`BE/src/main/java/com/petcare/platform/exception/AiUnavailableException.java`:
```java
package com.petcare.platform.exception;

/** 503 — BR-AI-04: AI chưa cấu hình, key sai, Gemini lỗi/hết hạn mức, vượt mức toàn hệ thống. */
public class AiUnavailableException extends PlatformException {
    public AiUnavailableException(String message) { super(message); }
}
```

`BE/src/main/java/com/petcare/module/identity/api/ConfigKey.java` — thêm 3 dòng trước comment `// AI`:
```java
    // AI (BR-AI-05)
    AI_CHAT_PER_MINUTE_PER_IP("ai.chat_per_minute_per_ip", INT),
    AI_CHAT_PER_DAY_PER_IP("ai.chat_per_day_per_ip", INT),
    AI_CHAT_PER_DAY_TOTAL("ai.chat_per_day_total", INT),
```

`BE/src/main/resources/db/migration/V13__ai_module.sql`:
```sql
-- 3 ConfigKey mới (BR-AI-05) — thêm vào system_configs
INSERT INTO system_configs (key, value, value_type, min_value, max_value, description)
VALUES
  ('ai.chat_per_minute_per_ip', '10', 'INT', 1, 100, 'Số câu hỏi tối đa mỗi IP mỗi phút (BR-AI-05)'),
  ('ai.chat_per_day_per_ip', '100', 'INT', 10, 10000, 'Số câu hỏi tối đa mỗi IP mỗi ngày (BR-AI-05)'),
  ('ai.chat_per_day_total', '1000', 'INT', 10, 100000, 'Số câu hỏi tối đa toàn hệ thống mỗi ngày (BR-AI-05)');

-- 3 bảng module AI (đặt tạm ở đây; dữ liệu seed ở migration sau nếu cần)
-- (Xem task 2 mới tạo bảng thật + seed 1 dòng ai_settings)
```

(SQL bảng sẽ viết ở Task 2.1; ở task 1 chỉ cần ConfigKey để app start được.)

**Step 1.4: Chạy test → xanh (green)**

```bash
cd BE && mvn test -Dtest='RateLimitExceededExceptionTest,AiUnavailableExceptionTest,GlobalExceptionHandlerTest,ConfigKeyTest,SystemConfigIT,SchemaMigrationIT'
# Expect: BUILD SUCCESS
```

**Step 1.5: Viết ADR-0036**

`docs/adr/0036-ai-module-foundation.md`:
```markdown
# ADR-0036: Module AI — nền tảng (2 errorCode + 3 ConfigKey + exception)

- **Ngày:** 2026-10-14 · **Trạng thái:** Accepted · **Người đề xuất:** Hiến (FE-1) + Mạnh (BE-1)

## Bối cảnh
Module `ai` mới (RAG + Gemini REST, vector `REAL[]` in-memory) cần:
1. Hai mã lỗi mới trong `platform/exception/ErrorCode` cho HTTP status 429 và 503 — `BR-AI-05` (rate limit IP) và `BR-AI-04` (AI chưa sẵn sàng / Gemini lỗi / vượt mức toàn hệ thống).
2. Ba tham số [CFG] mới trong `identity/api/ConfigKey` cho giới hạn tần suất — `BR-AI-05`.
3. Hai exception subclass mới ở `platform/exception` (convention 04 §4.2 tiêu chí 2: HTTP status khác default — base `BusinessRuleViolationException` chỉ trả 400).

## Quyết định
1. Thêm 2 enum `ErrorCode.TOO_MANY_REQUESTS` (HttpStatus 429) và `ErrorCode.SERVICE_UNAVAILABLE` (HttpStatus 503). Mapping thêm vào bảng ở `docs/convention/backend/04-exception-handling.md` §4.3.
2. Tạo 2 exception `RateLimitExceededException extends PlatformException` (kế thừa thẳng vì base 5 cái không có 429) và `AiUnavailableException extends PlatformException` (tương tự 503). Theo convention 04 §4.2 tiêu chí 2.
3. Thêm 3 hằng `ConfigKey` (INT) + 3 dòng `system_configs` trong V13, min-max theo spec mục 5. App dừng nếu thiếu (đã có cơ chế `SystemConfigService` kiểm tra).
4. Cập nhật `GlobalExceptionHandlerTest` với 2 case mới.
5. Migration V13 dùng chung cho task 1 + task 2 (chỉ phần system_configs ở task 1, phần 3 bảng ở task 2).

## Hệ quả
- Mọi `PlatformException` cũ không bị ảnh hưởng (chỉ thêm 2 mã).
- `ErrorResponse.errorCode` envelope mở rộng thêm 2 giá trị — FE mock + axios cần xử lý (xem task 5).
- Không cần sửa `SecurityConfig` (chat endpoint thuộc `/api/public/**` đã là PUBLIC_REQUESTS).
- Module `ai` chỉ dùng `identity.api.SystemConfigApi` (đọc [CFG]) + `platform` (audit, exception, security) — không import module khác.
- Sau task 1, app vẫn chạy bình thường, không có endpoint AI.

## Lý do chấp nhận
- Convention 04 §4.2 chỉ cho phép tạo exception riêng khi thoả ≥1 tiêu chí; HTTP status 429/503 không có trong base, nên 2 exception mới là bắt buộc.
- Cấu hình [CFG] qua `ConfigKey` đã chốt từ ADR-0004.
- Spec mục 14 đã chốt 2 mã lỗi + 3 ConfigKey với Mạnh.

## Module `ai` không có `api/` package (v1)

- V1 chỉ phục vụ 2 entry point: `/api/ai/**` (admin) + `/api/public/ai/chat` (công khai). Không có module nào khác cần gọi `ai`.
- Khi nào cần `ai/api/`: nếu module `care` muốn "tóm tắt care task bằng AI" hoặc module `content` muốn "AI gợi ý bài viết". Tạo lúc đó với interface `AiClient.chat(query, history, hits) → ChatResponse` — convention 01 §1.
- Trong v1, `KnowledgeIngestService`, `ChatService`, `AiConfigService` chỉ phục vụ controller của chính module `ai`. Không bị module khác gọi.

## Ghi chú về `TransactionSynchronization.afterCommit` (cho Task 2.4 và 4.1)

- Convention 07 §7.2 **cấm** `@TransactionalEventListener` (mọi phase) và `@Async`. `TransactionSynchronization.afterCommit()` không bị cấm chính danh, nhưng có cùng bản chất: side effect ngoài transaction.
- Trong module `ai`, việc cập nhật `VectorIndex` (in-memory) qua `afterCommit` được chấp nhận vì:
  1. Vector index là in-memory, không phải DB → không cần rollback cùng transaction.
  2. Khi app khởi động, `InMemoryVectorIndexBootstrap` nạp lại toàn bộ từ DB → sai lệch tạm thời tự đồng bộ.
  3. Một instance duy nhất → không có race giữa delete + search.
- Rủi ro chấp nhận: giữa commit DB và cập nhật vector (cùng thread, mili-giây), search có thể trả chunk đã xóa. Chấp nhận được vì `next request` sẽ thấy DB mới.
- Ghi ADR-0036 mục này để người review thấy đây là quyết định có chủ đích, không phải sơ suất.
```

**Step 1.6: Verify**

```bash
cd BE && mvn clean verify -Dtest='RateLimitExceededExceptionTest,AiUnavailableExceptionTest,GlobalExceptionHandlerTest,ConfigKeyTest,SystemConfigIT,SchemaMigrationIT' -DfailIfNoTests=false
# Expect: BUILD SUCCESS
```

**Step 1.7: Commit (chỉ khi user cho phép)**

```bash
git add BE/src/main/java/com/petcare/platform/exception/ErrorCode.java \
        BE/src/main/java/com/petcare/platform/exception/RateLimitExceededException.java \
        BE/src/main/java/com/petcare/platform/exception/AiUnavailableException.java \
        BE/src/main/java/com/petcare/module/identity/api/ConfigKey.java \
        BE/src/main/resources/db/migration/V13__ai_module.sql \
        BE/src/test/java/com/petcare/platform/exception/RateLimitExceededExceptionTest.java \
        BE/src/test/java/com/petcare/platform/exception/AiUnavailableExceptionTest.java \
        BE/src/test/java/com/petcare/platform/exception/GlobalExceptionHandlerTest.java \
        docs/adr/0036-ai-module-foundation.md
git commit -m "BE: platform — 2 errorCode mới (429, 503) + 3 ConfigKey cho module AI (BR-AI-05) + ADR-0036

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

### Task 2: Module `ai` skeleton — entity, repository, 3 bảng V13, ApiKeyCipher + LlmClient/VectorIndex interface

**Files:**
- Create: `BE/src/main/java/com/petcare/module/ai/entity/AiSettings.java`
- Create: `BE/src/main/java/com/petcare/module/ai/entity/KnowledgeDocument.java`
- Create: `BE/src/main/java/com/petcare/module/ai/entity/KnowledgeChunk.java`
- Create: `BE/src/main/java/com/petcare/module/ai/repository/AiSettingsRepository.java`
- Create: `BE/src/main/java/com/petcare/module/ai/repository/KnowledgeDocumentRepository.java`
- Create: `BE/src/main/java/com/petcare/module/ai/repository/KnowledgeChunkRepository.java`
- Create: `BE/src/main/java/com/petcare/module/ai/service/ApiKeyCipher.java`
- Create: `BE/src/main/java/com/petcare/module/ai/service/LlmClient.java` (interface)
- Create: `BE/src/main/java/com/petcare/module/ai/service/VectorIndex.java` (interface)
- Create: `BE/src/main/java/com/petcare/module/ai/service/InMemoryVectorIndex.java`
- Create: `BE/src/main/java/com/petcare/module/ai/service/InMemoryVectorIndexBootstrap.java`
- Modify: `BE/src/main/resources/db/migration/V13__ai_module.sql` (thêm 3 bảng)
- Modify: `BE/src/main/java/com/petcare/identity/api/SystemConfigApi.java` (chỉ để tham chiếu — không sửa)
- Create: `BE/src/main/java/com/petcare/module/ai/config/AiModuleConfig.java` (bean wiring)
- Create: `BE/src/test/java/com/petcare/module/ai/service/ApiKeyCipherTest.java`
- Create: `BE/src/test/java/com/petcare/module/ai/service/InMemoryVectorIndexTest.java`
- Create: `BE/src/test/java/com/petcare/module/ai/repository/SchemaMigrationAiTest.java` (kiểm 3 bảng + V13 + seed)
- Create: `BE/src/test/java/com/petcare/module/ai/service/InMemoryVectorIndexBootstrapIT.java`

**Step 2.1: Bổ sung V13 với 3 bảng + seed 1 dòng ai_settings**

`BE/src/main/resources/db/migration/V13__ai_module.sql` — thêm vào cuối file (sau phần system_configs ở task 1):
```sql
-- Bảng ai_settings: đúng 1 dòng, partial index giữ singleton
CREATE TABLE ai_settings (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider VARCHAR(30) NOT NULL CHECK (provider IN ('GEMINI')),
    chat_model VARCHAR(100),
    embedding_model VARCHAR(100) NOT NULL,
    embedding_dimensions INT NOT NULL CHECK (embedding_dimensions BETWEEN 128 AND 3072),
    api_key_encrypted BYTEA,
    api_key_last4 VARCHAR(4),
    system_prompt TEXT NOT NULL CHECK (char_length(system_prompt) BETWEEN 1 AND 4000),
    temperature NUMERIC(3,2) NOT NULL CHECK (temperature BETWEEN 0 AND 2),
    retrieval_top_k INT NOT NULL CHECK (retrieval_top_k BETWEEN 1 AND 10),
    max_output_tokens INT NOT NULL CHECK (max_output_tokens BETWEEN 256 AND 8192),
    updated_by BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_ai_settings_api_key_pair CHECK ((api_key_encrypted IS NULL) = (api_key_last4 IS NULL))
);
CREATE UNIQUE INDEX uq_ai_settings_singleton ON ai_settings ((true));
CREATE INDEX ix_ai_settings_updated_by ON ai_settings (updated_by);

-- Bảng knowledge_documents
CREATE TABLE knowledge_documents (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    category VARCHAR(30) NOT NULL CHECK (category IN ('FIRST_AID','NUTRITION','VACCINE','CLINICAL','GENERAL')),
    file_name VARCHAR(255),
    content TEXT NOT NULL CHECK (char_length(content) BETWEEN 1 AND 200000),
    status VARCHAR(30) NOT NULL CHECK (status IN ('PROCESSING','INDEXED','ERROR')),
    error_message VARCHAR(500),
    chunk_count INT NOT NULL DEFAULT 0,
    indexed_embedding_model VARCHAR(100),
    indexed_at TIMESTAMPTZ,
    created_by BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_knowledge_documents_status_updated_at ON knowledge_documents (status, updated_at);
CREATE INDEX ix_knowledge_documents_created_by ON knowledge_documents (created_by);

-- Bảng knowledge_chunks
CREATE TABLE knowledge_chunks (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES knowledge_documents(id) ON DELETE RESTRICT,
    chunk_index INT NOT NULL,
    content TEXT NOT NULL,
    embedding REAL[] NOT NULL,
    embedding_model VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (document_id, chunk_index)
);

-- Seed 1 dòng ai_settings (BR-AI-01..06)
INSERT INTO ai_settings (provider, embedding_model, embedding_dimensions, system_prompt, temperature, retrieval_top_k, max_output_tokens)
VALUES (
    'GEMINI',
    'gemini-embedding-001',
    768,
    'Bạn là trợ lý chăm sóc thú cưng của PetCare. Trả lời ngắn gọn, thân thiện, dễ hiểu về chăm sóc, dinh dưỡng, sơ cứu ban đầu và tiêm phòng cho chó mèo.',
    0.30, 5, 2048
);
```

**Step 2.2: Entity + Repository**

`BE/src/main/java/com/petcare/module/ai/entity/AiSettings.java`:
```java
package com.petcare.module.ai.entity;

import com.petcare.platform.model.TimestampedEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ai_settings")
public class AiSettings extends TimestampedEntity {

    public enum Provider { GEMINI }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Provider provider = Provider.GEMINI;

    @Column(name = "chat_model", length = 100)
    private String chatModel;

    @Column(name = "embedding_model", nullable = false, length = 100)
    private String embeddingModel;

    @Column(name = "embedding_dimensions", nullable = false)
    private int embeddingDimensions;

    @Column(name = "api_key_encrypted")
    private byte[] apiKeyEncrypted;

    @Column(name = "api_key_last4", length = 4)
    private String apiKeyLast4;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String systemPrompt;

    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal temperature = new BigDecimal("0.30");

    @Column(name = "retrieval_top_k", nullable = false)
    private int retrievalTopK = 5;

    @Column(name = "max_output_tokens", nullable = false)
    private int maxOutputTokens = 2048;

    @Column(name = "updated_by")
    private Long updatedBy;

    // getters, setters, equals, hashCode (theo convention TimestampedEntity)
}
```

`KnowledgeDocument.java` + `KnowledgeChunk.java` — tương tự (xem spec mục 5 cho schema đầy đủ).

3 Repository extends `JpaRepository` — query methods: `findByStatusOrderByUpdatedAtAsc`, `findByIdForUpdate` native (tương tự ADR-0026 mẫu cho staff_profiles), `findByDocumentIdOrderByChunkIndexAsc` (cho `InMemoryVectorIndexBootstrap`).

**Step 2.3: ApiKeyCipher + test TDD**

`BE/src/test/java/com/petcare/module/ai/service/ApiKeyCipherTest.java` — viết trước (red):
```java
class ApiKeyCipherTest {
    private static final String BASE64_32_BYTES = "kQkzM0Z4VGVzdFNlY3JldEtleUZvclRlc3RzMTIzNA=="; // 32 bytes decoded
    private final ApiKeyCipher cipher = new ApiKeyCipher(BASE64_32_BYTES);

    @Test void encryptThenDecryptReturnsSameString() {
        String plain = "AIzaSyTestKey1234567890123456789012345";
        String last4 = plain.substring(plain.length() - 4);
        String b64 = cipher.encrypt(plain, last4);
        assertThat(b64).isNotEqualTo(plain);
        DecryptedKey out = cipher.decrypt(b64, last4);
        assertThat(out.plain()).isEqualTo(plain);
        assertThat(out.last4()).isEqualTo(last4);
    }

    @Test void wrongSecretFailsToDecrypt() {
        var otherCipher = new ApiKeyCipher("OTHER32BYTEKEY00000000000000000000X");
        String plain = "AIzaSyTest";
        String b64 = cipher.encrypt(plain, "t4st");
        assertThatThrownBy(() -> otherCipher.decrypt(b64, "t4st"))
            .isInstanceOf(ApiKeyCipher.DecryptionException.class);
    }

    @Test void tamperedCiphertextFails() {
        String plain = "AIzaSyTest";
        String b64 = cipher.encrypt(plain, "t4st");
        // flip a byte in middle
        byte[] bytes = Base64.getDecoder().decode(b64);
        bytes[bytes.length / 2] ^= 1;
        String tampered = Base64.getEncoder().encodeToString(bytes);
        assertThatThrownBy(() -> cipher.decrypt(tampered, "t4st"))
            .isInstanceOf(ApiKeyCipher.DecryptionException.class);
    }

    @Test void encryptionReadyFalseWhenSecretMissing() {
        ApiKeyCipher c = new ApiKeyCipher(null);
        assertThat(c.encryptionReady()).isFalse();
    }

    @Test void encryptionReadyFalseWhenSecretWrongLength() {
        ApiKeyCipher c = new ApiKeyCipher("c2hvcnQ="); // 5 bytes decoded
        assertThat(c.encryptionReady()).isFalse();
    }
}
```

`ApiKeyCipher.java`:
```java
package com.petcare.module.ai.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

/** AES-256-GCM. IV 12B, tag 128, AAD = "ai_settings.api_key" (mục 9 spec). */
@Component
public class ApiKeyCipher {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyCipher.class);
    private static final String TRANSFORM = "AES/GCM/NoPadding";
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private static final String AAD = "ai_settings.api_key";

    private final SecretKeySpec keySpec; // null khi encryptionReady = false
    private final boolean encryptionReady;

    public ApiKeyCipher(@Value("${app.ai.key-encryption-secret:}") String base64Secret) {
        if (base64Secret == null || base64Secret.isBlank()) {
            this.keySpec = null;
            this.encryptionReady = false;
            return;
        }
        try {
            byte[] raw = Base64.getDecoder().decode(base64Secret);
            if (raw.length != 32) {
                log.error("AI_KEY_ENCRYPTION_SECRET must decode to 32 bytes, got {}", raw.length);
                this.keySpec = null;
                this.encryptionReady = false;
            } else {
                this.keySpec = new SecretKeySpec(raw, "AES");
                this.encryptionReady = true;
            }
        } catch (IllegalArgumentException ex) {
            log.error("AI_KEY_ENCRYPTION_SECRET is not valid base64: {}", ex.getMessage());
            this.keySpec = null;
            this.encryptionReady = false;
        }
    }

    public boolean encryptionReady() { return encryptionReady; }

    public String encrypt(String plain, String last4) {
        if (!encryptionReady) throw new IllegalStateException("Encryption not ready (secret missing or wrong length)");
        try {
            byte[] iv = new byte[IV_LEN];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(AAD.getBytes());
            byte[] ct = cipher.doFinal(plain.getBytes());
            ByteBuffer buf = ByteBuffer.allocate(iv.length + ct.length);
            buf.put(iv).put(ct);
            return Base64.getEncoder().encodeToString(buf.array());
        } catch (Exception ex) {
            throw new IllegalStateException("Encryption failed", ex);
        }
    }

    public DecryptedKey decrypt(String stored, String last4) {
        if (!encryptionReady) throw new DecryptionException("Encryption not ready");
        try {
            byte[] all = Base64.getDecoder().decode(stored);
            byte[] iv = new byte[IV_LEN];
            System.arraycopy(all, 0, iv, 0, IV_LEN);
            byte[] ct = new byte[all.length - IV_LEN];
            System.arraycopy(all, IV_LEN, ct, 0, ct.length);
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(AAD.getBytes());
            byte[] plain = cipher.doFinal(ct);
            return new DecryptedKey(new String(plain), last4);
        } catch (Exception ex) {
            throw new DecryptionException("Decryption failed", ex);
        }
    }

    public record DecryptedKey(String plain, String last4) {}
    public static class DecryptionException extends RuntimeException {
        public DecryptionException(String msg) { super(msg); }
        public DecryptionException(String msg, Throwable cause) { super(msg, cause); }
    }
}
```

**Step 2.4: VectorIndex interface + InMemoryVectorIndex + Bootstrap**

`BE/src/main/java/com/petcare/module/ai/service/VectorIndex.java`:
```java
package com.petcare.module.ai.service;

import java.util.List;

public interface VectorIndex {
    void replaceDocument(long documentId, List<IndexedChunk> chunks);
    void removeDocument(long documentId);
    List<Hit> search(float[] query, String embeddingModel, int dimensions, int topK, double minScore);

    record IndexedChunk(int chunkIndex, String content, float[] embedding) {}
    record Hit(long documentId, int chunkIndex, String content, String title, String category, double score) {}
}
```

`InMemoryVectorIndex.java` — ConcurrentHashMap lưu `documentId → List<IndexedChunk>`, vector đã chuẩn hóa L2. Cosine = dot(query, chunk). Filter `chunk.embedding.length == dimensions` và `chunk.embeddingModel` chứa `@<dims>`. Test red-green tương tự (xem spec mục 12 `InMemoryVectorIndex`).

`InMemoryVectorIndexBootstrap.java` — `@Component` với `@EventListener(ApplicationReadyEvent.class)`: query `KnowledgeChunkRepository.findAllByOrderByDocumentIdAscChunkIndexAsc()`, decode `REAL[]` từ JDBC sang `float[]` (dùng `ResultSet.getArray("embedding")` → `Float[]` → convert), gọi `replaceDocument` theo từng document. Cũng implement `TransactionSynchronization.afterCommit` cho `AiIndexService` (sẽ tạo ở Task 4) gọi `replaceDocument/removeDocument` sau commit.

**Step 2.5: LlmClient interface**

`LlmClient.java`:
```java
package com.petcare.module.ai.service;

import java.util.List;

public interface LlmClient {
    List<ModelInfo> listModels(String apiKey) throws LlmException;
    List<float[]> embed(String apiKey, String model, List<String> texts, EmbeddingPurpose purpose) throws LlmException;
    GenerateResult generate(String apiKey, String model, GenerateRequest req) throws LlmException;

    enum EmbeddingPurpose { DOCUMENT, QUERY }
    record ModelInfo(String name, String displayName, Integer inputTokenLimit, Integer outputTokenLimit) {}
    record GenerateRequest(
        String systemInstruction,
        List<Content> contents,
        Double temperature,
        int maxOutputTokens,
        ResponseSchema responseSchema
    ) {}
    record Content(String role, String text) {}
    record ResponseSchema(String name, java.util.Map<String, Object> schema) {}
    record GenerateResult(String answer, boolean needsVetVisit, boolean emergency, Usage usage, String finishReason) {}
    record Usage(int promptTokens, int completionTokens, int totalTokens) {}

    class LlmException extends RuntimeException {
        public LlmException(String msg) { super(msg); }
        public LlmException(String msg, Throwable cause) { super(msg, cause); }
    }
}
```

`GeminiClient` (impl thật) sẽ viết ở Task 3 (cần test nhiều với `MockRestServiceServer`).

**Step 2.6: AiModuleConfig — bean wiring**

```java
@Configuration
@EnableConfigurationProperties
@ComponentScan(basePackages = "com.petcare.module.ai")
public class AiModuleConfig {
    // Bean RestClient (Builder) với base URL Gemini, timeouts connect=5s read=30s.
    @Bean
    public RestClient geminiRestClient(RestClient.Builder builder) {
        return builder
            .baseUrl("https://generativelanguage.googleapis.com/v1beta")
            .requestFactory(new SimpleClientHttpRequestFactory() {{
                setConnectTimeout(5_000); setReadTimeout(30_000);
            }})
            .build();
    }
}
```

**Step 2.7: Test SchemaMigration**

`BE/src/test/java/com/petcare/module/ai/repository/SchemaMigrationAiTest.java`:
- Kiểm `information_schema.tables` có `ai_settings`, `knowledge_documents`, `knowledge_chunks`.
- Seed 1 dòng `ai_settings` tồn tại.
- 3 index mới (`uq_ai_settings_singleton`, `ix_knowledge_documents_status_updated_at`, `ix_knowledge_documents_created_by`).
- Cập nhật `SchemaMigrationIT` (file cũ) — `ERD_TABLES` 55 → 58, `STATE_COLUMNS` thêm `provider`, `category`, `status`.

**Step 2.8: Chạy test → xanh**

```bash
cd BE && mvn clean verify -Dtest='ApiKeyCipherTest,InMemoryVectorIndexTest,SchemaMigrationAiTest,SchemaMigrationIT,InMemoryVectorIndexBootstrapIT' -DfailIfNoTests=false
# Expect: BUILD SUCCESS
```

**Step 2.9: Commit (nếu user cho phép)**

```bash
git add BE/src/main/java/com/petcare/module/ai/ \
        BE/src/main/resources/db/migration/V13__ai_module.sql \
        BE/src/test/java/com/petcare/module/ai/ \
        BE/src/test/java/com/petcare/platform/exception/SchemaMigrationIT.java
git commit -m "BE: module ai skeleton (entity, repository, ApiKeyCipher, VectorIndex, V13) + 3 bảng

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---

(Tiếp Task 3, 4, 5 ở các file phụ — xem `2026-10-13-ai-rag-chatbot-tasks-3-5.md`.)
