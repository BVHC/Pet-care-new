# Review: Plan `2026-10-13-ai-rag-chatbot.md` (module AI v1)

> **Người đọc:** team (Mạnh, Dũng, Hiến) · **Ngày:** 2026-10-14
> **Phạm vi review:** đối chiếu plan với 6 ADR mới nhất (0030–0035), 4 convention BE (01, 02, 04, 06, 07, 08), spec `2026-10-11-ai-rag-chatbot-design.md`, code thật (staff admin pattern).

## Tóm tắt

Plan có **chiều sâu tốt**, **bám sát spec**, **chia task TDD rõ ràng**. Phát hiện **5 vấn đề cần sửa trước khi code** (gồm 2 critical), **6 điểm tốt nên giữ**, **7 câu hỏi cần người dùng chốt**, **0 issue về bảo mật key** (đã làm đúng).

Đánh dấu mức độ:
- 🔴 **critical** — vi phạm convention hiện hành, code sẽ fail review hoặc không compile đúng
- 🟡 **medium** — cần chốt quyết định kiến trúc trước khi viết code
- 🟢 **low** — sửa nhỏ, không chặn progress

---

## Vấn đề cần sửa

### 🔴 1. Vi phạm convention 07 §7.2 — `@TransactionalEventListener` / `AFTER_COMMIT` bị cấm

**Vị trí plan:** Task 2 Step 2.4 (`InMemoryVectorIndexBootstrap.java`), Task 4 Step 4.1 (`KnowledgeIngestService.delete` "Sau commit → `VectorIndex.removeDocument(id)` qua `TransactionSynchronization`").

**Vấn đề:** Convention 07 §7.2 ghi rõ:
> "**Cấm:** `@TransactionalEventListener` (mọi phase, kể cả `AFTER_COMMIT`), `@Async` hoặc multicaster bất đồng bộ, `REQUIRES_NEW` trong chuỗi listener, gửi email/push trực tiếp"

Plan dùng `TransactionSynchronization.afterCommit()` (qua `TransactionSynchronizationManager`) — đây là một dạng "sau commit" về bản chất; dù không bị cấm chính danh, nó cùng vấn đề với `@TransactionalEventListener(AFTER_COMMIT)`: side effect ngoài transaction, khó rollback khi lỗi.

**Tuy nhiên** — trong trường hợp này, việc cập nhật `VectorIndex` (in-memory) **không cần rollback vì nó không phải DB**, và việc xảy ra "lệch" (vector có nhưng DB xóa) được chấp nhận vì `InMemoryVectorIndex` bootstrap lại toàn bộ lúc `ApplicationReadyEvent` (đã có trong plan). Vậy nên dùng `TransactionSynchronization.afterCommit()` là chấp nhận được, nhưng phải ghi rõ **lý do chấp nhận rủi ro** trong ADR-0036 (hoặc 1 ADR riêng cho module `ai`).

**Cách sửa:**
- Task 2.4 — dùng `TransactionSynchronization.afterCommit()` (OK), bổ sung comment trong plan: "Chấp nhận rủi ro: vector index được nạp lại lúc `ApplicationReadyEvent`. Không có race giữa delete + search vì chỉ 1 instance."
- Task 4.1 — tương tự. Có thể đơn giản hơn: gọi `vectorIndex.removeDocument(id)` **trong transaction** (cùng `delete`), vì in-memory state không rollback. Rồi ở commit, nếu có lỗi DB, vector đã xóa nhưng DB chưa xóa → bootstrap lại sẽ nạp lại. OK.

**Gợi ý đơn giản nhất:** Gọi `vectorIndex.replaceDocument/removeDocument` **trong cùng transaction** (sau khi flush OK). In-memory state tự nhiên không rollback → chấp nhận sai lệch tạm thời, bootstrap sẽ đồng bộ lại.

### 🔴 2. Cấm dùng `recordIndependently` chỉ cho "thất bại mà audit phải còn"

**Vị trí plan:** Task 3 Step 3.5 (`AiConfigService.setApiKey`).

**Quan sát:** Spec mục 8 bước 5 chỉ ghi audit `AI_API_KEY_CHANGED` (thành công). Spec không yêu cầu audit khi set key thất bại (Gemini từ chối). Nhưng convention 08 §8.2 ghi rõ: "**Chỉ** sự kiện thất bại mà audit phải còn dù nghiệp vụ rollback" — tức `recordIndependently` là cho **failure** mới audit.

**Vấn đề:** Plan tôi nói rõ `AI_API_KEY_CHANGED` (chỉ thành công). Nhưng cũng nên audit khi Gemini từ chối key (security audit — admin cố set key sai). Theo convention, đây là failure nên dùng `recordIndependently` với mã mới (ví dụ `AI_API_KEY_REJECTED`).

**Cách sửa:** Bổ sung vào plan Task 3:
```java
} catch (LlmException ex) {
    auditRecorder.recordIndependently(
        AuditEntry.of(AiAuditActions.AI_API_KEY_REJECTED)
            .entity("ai_settings", 1L)
            .reason("Gemini từ chối key"));
    throw new BusinessRuleViolationException("BR-AI-01", "Gemini từ chối key — kiểm tra lại key");
}
```
Đăng ký `AiAuditActions.AI_API_KEY_REJECTED` trong `module/ai/service/AiAuditActions.java` (theo pattern `IdentityAuditActions`, `QtAuditActions`).

### 🟡 3. DTO phải là Java record (convention 02 §2)

**Vị trí plan:** Task 2 Step 2.1 (AiSettings entity), Task 3 (nhiều DTO).

**Vấn đề:** Convention 02 §2 ghi: "DTO là **Java record**, tên theo 03-naming-convention". Plan tôi viết DTO dạng class (cho `AiSettings` cũng vậy), dù có dùng MapStruct.

**Lưu ý:** Entity thì class Java thường (cần field, equals, hashCode). DTO mới là record. Plan tôi có chỗ viết `public class AiSettings extends TimestampedEntity` (entity — OK) và `public class AiConfig { ... }` (DTO — sai, phải record).

**Cách sửa:** Tất cả DTO trong plan → `public record AiConfig(Provider provider, ...) {}`. Đã có 1 số chỗ tôi viết `record` đúng (ChatResponse, ChatSource). Các chỗ còn lại: `AiConfig`, `AiModel`, `AiModelList`, `UpdateAiConfigRequest`, `SetApiKeyRequest`, `KnowledgeDocumentSummary`, `KnowledgeDocument`, `CreateKnowledgeDocumentRequest`, `ChatRequest`, `ChatMessage` — tất cả phải là record.

### 🟡 4. Dùng MapStruct thật, không viết mapper tay

**Vị trí plan:** Task 3 Step 3.5 (`AiConfigMapper`).

**Vấn đề:** Convention 02 §2: "Mapping Entity ↔ DTO dùng **MapStruct** (`@Mapper(componentModel = "spring")`), không viết mapper tay". Plan tôi viết `AiConfigMapper` interface với method thủ công — sai nguyên tắc, mặc dù thực tế pattern hiện có dùng MapStruct. (Xem `StaffAdminMapper` thật: annotation `@Mapper(componentModel = "spring")` + `@Mapping(...)` từng field.)

**Cách sửa:** Plan đã ghi `@Mapper(componentModel = "spring")` — chỉ cần đảm bảo tôi sẽ dùng annotation `@Mapping`, không viết tay. Tốt nếu chỉnh lại Step 3.5 để dùng `@Mapping(source = "apiKeyLast4", target = "apiKeyLast4")` thay vì `return new AiConfig(...)`.

### 🟡 5. Lỗi Gemini phải throw `AiUnavailableException` (503), không phải `BusinessRuleViolationException` (400)

**Vị trí plan:** Task 3 Step 3.5 (`AiConfigService.setApiKey`).

**Vấn đề:** Plan tôi ghi: "gọi `GeminiClient.listModels(plainKey)` test key — nếu fail → `BusinessRuleViolationException("BR-AI-01", "Gemini từ chối key")`". Sai! Lỗi này **không phải vi phạm business rule** (key hợp lệ format, không vi phạm rule `BR-AI-01..06` về cấu hình hệ thống) — nó là **lỗi từ dịch vụ bên thứ 3**. Nên throw `AiUnavailableException` (503) hoặc 400 riêng.

**Cách sửa:** Theo spec mục 8 bước 5, khi Gemini từ chối key, plan nên trả **400 với BR-AI-01** (vì cấu hình sai từ phía admin, không phải hệ thống). Nhưng trong spec BR-AI-01 chỉ nói "API key Gemini không hợp lệ hoặc bị thu hồi" — đây vẫn là "key sai", không phải "AI chưa sẵn sàng". Vậy 400 OK.

Tuy nhiên, nếu Gemini lỗi do vượt quota (429), plan nên trả `AiUnavailableException` (503). Phân biệt trong `GeminiClient`:
- HTTP 400/401/403 (key sai) → throw `BusinessRuleViolationException(BR-AI-01)` (cho `setApiKey`).
- HTTP 429 (quota) hoặc 5xx (lỗi server) → throw `LlmException`; `ChatService` sẽ bắt và trả `AiUnavailableException`.

**Sửa:** Thêm 2 method trong `GeminiClient` để rõ ý định: `validateApiKey(String)` (luôn 400 nếu fail) và `generate/embed` (luôn throw `LlmException`; caller bắt).

### 🟢 6. `AiIndexJob` không audit (đúng), nhưng cần rõ actor là "hệ thống"

**Vị trí plan:** Task 4 Step 4.2.

**Vấn đề nhỏ:** Convention 08 §8.2: "Không có phiên đăng nhập → hệ thống (2 cột actor NULL), dùng cho job ST*". Plan tôi ghi "Job không audit" — đúng, nhưng nếu sau này muốn thêm audit (vd "tài liệu X được embed bởi ST*"), cần dùng `AuditEntry.system()` (chưa có helper, kiểm tra `AuditEntry`).

**Cách sửa:** Không sửa. Ghi chú thêm vào plan: "Job không audit (actor = NULL, hệ thống). Khi cần thêm audit, dùng `AuditEntry.system()` (xem ADR-0001 §4)."

### 🟢 7. Plan không ghi rõ "facade hay service" cho `ChatService`

**Vị trí plan:** Task 4 Step 4.3 (`ChatService.chat`).

**Vấn đề nhỏ:** `ChatService.chat` gọi `GeminiClient.embed` + `generate` (cả 2 là HTTP call, không cần DB). Không có BCrypt. Có `chunkRepository.countByEmbeddingModel` (1 query đơn giản). Có `vectorIndex.search` (in-memory). Có `keyCipher.decrypt` (CPU nặng 1 chút, nhưng không như BCrypt).

→ `ChatService` nên là **service thường** (`@Transactional` bao cả query count + log an toàn). Không cần facade như `StaffAdminService`. OK.

**Cách sửa:** Plan tôi viết "service thường" — đúng. Bổ sung comment "ChatService là @Transactional bao query `count` (BR-AI-04). Không có BCrypt nên không cần facade."

### 🟢 8. `PublicChatController` nên dùng `request.getRemoteAddr()` qua `RequestContextHolder` chứ không phải inject `HttpServletRequest`

**Vị trí plan:** Task 4 Step 4.3.

**Vấn đề nhỏ:** Convention 02 cho controller không nhận `HttpServletRequest` (nên controller chỉ nhận `@Valid @RequestBody`). IP nên đọc ở service qua `RequestContextHolder.currentRequestAttributes()` hoặc qua bean `ClientIpResolver` (đã có từ ADR-0002).

**Cách sửa:** Plan thay vì inject `HttpServletRequest` ở controller, để `ChatService` tự lấy IP. Xem pattern `NotificationOutboxJob` (cũng cần IP, dùng `ClientIpHolder` hoặc tương tự).

### 🟢 9. ADR-0036 cần ghi rõ "vì sao không có `api/` package"

**Vị trí plan:** Task 1 Step 1.5 (ADR-0036).

**Vấn đề nhỏ:** Convention 01 §1: "Phần công khai của module là package `api/`". Module `ai` không có `api/` → nếu có module nào cần gọi `ai` (ví dụ `care` muốn "tóm tắt care task bằng AI"), phải vi phạm convention.

**Cách sửa:** ADR-0036 nên ghi: "Module `ai` không có `api/` trong v1 vì chỉ phục vụ 2 entry point: admin config + public chat. Khi có module khác cần gọi, tạo `api/` với interface `AiClient.chat(query, history, hits) → ChatResponse`."

### 🟢 10. Plan ghi "FK" trong V13 không khớp tên cột thật

**Vị trí plan:** Task 1 Step 1.3, Task 2 Step 2.1 (V13 SQL).

**Quan sát:** Migration V12 mới nhất (theo `time.md` L22) đã có. Plan tôi dùng V13 — OK theo xác nhận người dùng. Nhưng tôi viết `REFERENCES accounts(id) ON DELETE RESTRICT` cho `updated_by` — cần check xem cột `accounts.id` thật (không phải `account_id`). Đọc nhanh: erd mục accounts có `id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY` → OK.

**Cách sửa:** Không cần. Nhưng cần verify bằng `SchemaMigrationIT` chạy thật trước khi merge.

---

## Điểm tốt nên giữ

✅ **Tách interface (`LlmClient`, `VectorIndex`)** — đúng pattern Adapter, dễ đổi Gemini sang OpenAI/Claude hoặc vector sang pgvector sau. Xem pattern `BranchApi`/`BranchService` đã có trong project.

✅ **ADR-0036 (ghi nhận 2 errorCode + 3 ConfigKey + exception classes)** — đúng convention 04 §4.2 yêu cầu "phải sửa `platform/` và ghi ADR".

✅ **Tách `AiIndexJob` thành cron riêng** — đúng ADR-0007 và convention 07 §7.4.

✅ **`PromptBuilder` unit test bắt buộc** (Review Focus 3) — phù hợp với spec mục 8, đảm bảo luật cứng không bị bypass qua UI.

✅ **`OutputCaptureExtension` để bắt log key** (Review Focus 1) — defensive nhưng cần thiết với dữ liệu nhạy cảm.

✅ **`TransactionSynchronizationManager.afterCommit`** — mặc dù cần chú ý (mục 1 ở trên), approach này đúng hơn `@TransactionalEventListener` (cấm theo convention 07).

---

## Câu hỏi cần người dùng chốt

| # | Câu hỏi | Mặc định plan | Lý do cần hỏi |
|---|---|---|---|
| Q1 | Có audit khi `setApiKey` thất bại (Gemini từ chối)? | Mục 2: thêm `AI_API_KEY_REJECTED` qua `recordIndependently` | Spec không nói. Nếu có, cần thêm mã audit mới. |
| Q2 | Module `ai` cần `api/` package không? | Mục 9: không (v1 chỉ phục vụ 2 entry point) | Convention 01 §1 mặc định có. Nếu `care` cần gọi → phải có. |
| Q3 | Job `AiIndexJob` chạy mỗi 10 giây (cron `0/10 * * * * *`) — có quá nhanh? | Có, để demo reindex nhanh | Production nên chậm hơn (5–10 phút). Default v1: 10s. |
| Q4 | Có cần `getConfig` trả `chatModel: null` khi chưa chọn? | Có, khi `chatModel == null` thì `ChatService` trả 503 | Spec mục 8 có đề cập. Plan đã đúng. |
| Q5 | Embedding model giả dim `gemini-embedding-001@1536` có còn khả thi? | Có (Gemini hỗ trợ Matryoshka) | Cần verify trong test tích hợp với key thật. |
| Q6 | Tài liệu `.md` upload có cần parse heading? | Có (TextChunker tách theo `#`) | Markdown là format phổ biến nhất cho nội dung y khoa. |
| Q7 | `AiConfigService` là 1 service hay tách `ApiKeyService` riêng? | 1 service | Tuỳ độ phức tạp. V1: 1 service, có thể tách sau. |

---

## Đối chiếu spec từng mục

| Spec mục | Plan có? | Ghi chú |
|---|---|---|
| 3 — Use cases UC90–92 | ✅ qua 1 endpoint #10 (chat) + Knowledge + Config | OK |
| 5 — Schema 3 bảng | ✅ V13 đầy đủ | OK (xem mục 10 ở trên) |
| 6 — 10 endpoint | ✅ 1–10 | OK |
| 7 — Phân quyền (ADMIN vs SUPER_MANAGER) | ✅ | OK |
| 8 — Luồng chi tiết từng endpoint | ✅ | OK |
| 9 — Bảo mật (AES-256-GCM, AAD, IV) | ✅ | OK |
| 10 — Rate limit 3 mức | ✅ (3 ConfigKey) | OK |
| 12 — Đánh giá 25 câu | ✅ phụ lục C | OK |
| 13 — Y khoa cần VET review | ✅ đề cập trong phụ lục A | OK |
| 14 — Điều kiện tiên quyết | ✅ mục "Điều kiện tiên quyết" đầu plan | OK |

---

## Đề xuất thứ tự sửa

1. **Trước khi code:** sửa mục 3, 4, 5 (3 thay đổi nhỏ), cập nhật plan.
2. **Trước khi merge Task 1:** review ADR-0036 với team (mục 1, 2, 9).
3. **Trước khi merge Task 3:** chốt Q1 (audit rejection) với Mạnh.
4. **Trước khi merge Task 4:** test integration với key thật Gemini.
5. **Trước khi merge Task 5:** review FE component, đặc biệt mascot (gửi `history` qua API).

---

## Kết luận

**Plan chất lượng tốt, an toàn để bắt đầu code** sau khi sửa 5 mục 🔴🟡. Sửa nhanh, không tốn effort.

Câu hỏi Q1, Q2 cần người dùng chốt (tôi sẽ chờ phản hồi trước khi ghi Task 1).

---

**Người viết review:** Claude · **Ngày:** 2026-10-14
