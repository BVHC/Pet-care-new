# Module AI — Task 4: KnowledgeIngest + AiIndexJob + PublicChat (tiếp theo)

> Tiếp theo plan chính + `2026-10-13-ai-rag-chatbot-tasks-3-5.md`.

---

### Task 4: KnowledgeDocument (5 endpoint #5-#9) + AiIndexJob + PublicChat (1 endpoint #10) + ChatService

**Files:**
- Create: `BE/src/main/java/com/petcare/module/ai/dto/KnowledgeDocumentSummary.java` (record)
- Create: `BE/src/main/java/com/petcare/module/ai/dto/KnowledgeDocument.java` (record)
- Create: `BE/src/main/java/com/petcare/module/ai/dto/CreateKnowledgeDocumentRequest.java` (record)
- Create: `BE/src/main/java/com/petcare/module/ai/dto/ChatRequest.java` (record)
- Create: `BE/src/main/java/com/petcare/module/ai/dto/ChatMessage.java` (record)
- Create: `BE/src/main/java/com/petcare/module/ai/dto/ChatResponse.java` (record)
- Create: `BE/src/main/java/com/petcare/module/ai/dto/ChatSource.java` (record)
- Create: `BE/src/main/java/com/petcare/module/ai/mapper/KnowledgeDocumentMapper.java`
- Create: `BE/src/main/java/com/petcare/module/ai/service/KnowledgeIngestService.java`
- Create: `BE/src/main/java/com/petcare/module/ai/service/ChatService.java`
- Create: `BE/src/main/java/com/petcare/module/ai/job/AiIndexJob.java`
- Create: `BE/src/main/java/com/petcare/module/ai/controller/KnowledgeDocumentController.java`
- Create: `BE/src/main/java/com/petcare/module/ai/controller/PublicChatController.java`
- Modify: `BE/src/main/resources/application.yml` (thêm `app.jobs.ai-index.cron: "0/10 * * * * *"`, `app.ai.key-encryption-secret: ${AI_KEY_ENCRYPTION_SECRET:}`)
- Modify: `BE/src/main/resources/application-test.yml` (thêm `app.jobs.ai-index.cron: "-"`)
- Create: `BE/src/test/java/com/petcare/module/ai/service/KnowledgeIngestServiceTest.java`
- Create: `BE/src/test/java/com/petcare/module/ai/service/ChatServiceTest.java`
- Create: `BE/src/test/java/com/petcare/module/ai/job/AiIndexJobTest.java`
- Create: `BE/src/test/java/com/petcare/module/ai/controller/KnowledgeDocumentIT.java`
- Create: `BE/src/test/java/com/petcare/module/ai/controller/PublicChatIT.java`
- Create: `BE/src/test/java/com/petcare/module/ai/job/AiIndexJobIT.java`
- Create: `BE/src/test/java/com/petcare/module/ai/controller/RateLimitIT.java`

**Step 4.1: KnowledgeIngestService + 5 endpoint #5-#9**

`KnowledgeIngestService.java`:
- `listSummaries(category, q, page, size)`: query với filter (nếu `q` thì `title ILIKE %q%`), map `KnowledgeDocumentSummary` (không có `content`).
- `getDetail(id)`: trả `KnowledgeDocument` đầy đủ (có `content`). 404 nếu không tồn tại.
- `create(req, actorId)`: validate (BR-AI-02: 1-200000 ký tự, fileName null hoặc đuôi `.txt`/`.md`); INSERT `status='PROCESSING'`, `chunk_count=0`, `created_by=actorId`. Trả `KnowledgeDocument`. KHÔNG audit.
- `reindex(id)`: set `status='PROCESSING'`, `error_message=null`. Trả `KnowledgeDocument`.
- `delete(id)`: hard delete (BR-AI-02 cho phép). Sau commit → `VectorIndex.removeDocument(id)` qua `TransactionSynchronization`.

`KnowledgeDocumentController.java`:
```java
@RestController
@RequestMapping("/api/ai/documents")
public class KnowledgeDocumentController {
    @GetMapping @PreAuthorize("hasRole('SUPER_MANAGER')")
    public ApiResponse<PageResponse<KnowledgeDocumentSummary>> list(...) { ... }

    @GetMapping("/{id}") @PreAuthorize("hasRole('SUPER_MANAGER')")
    public ApiResponse<KnowledgeDocument> get(@PathVariable long id) { ... }

    @PostMapping @PreAuthorize("hasRole('SUPER_MANAGER')")
    public ResponseEntity<ApiResponse<KnowledgeDocument>> create(@Valid @RequestBody CreateKnowledgeDocumentRequest req) { ... }

    @PostMapping("/{id}/reindex") @PreAuthorize("hasRole('SUPER_MANAGER')")
    public ApiResponse<KnowledgeDocument> reindex(@PathVariable long id) { ... }

    @DeleteMapping("/{id}") @PreAuthorize("hasRole('SUPER_MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) { ... }
}
```

`KnowledgeIngestServiceTest.java` + `KnowledgeDocumentIT.java` (test mỗi endpoint: 200/403/401/404 + validation 400).

**Step 4.2: AiIndexJob + IT**

`AiIndexJob.java`:
- `@Scheduled(cron = "${app.jobs.ai-index.cron}", zone = TimeConfig.BUSINESS_ZONE_ID)`.
- `run()`: inject `AiConfigService`, `KnowledgeDocumentRepository`, `LlmClient` (interface), `TextChunker`, `KnowledgeChunkRepository`, `InMemoryVectorIndex`, `ApiKeyCipher`.
- Nếu `!apiConfigService.getConfig().apiKeyConfigured()` hoặc `!apiKeyCipher.encryptionReady()` → log INFO "AI not ready", return.
- Lấy tối đa 5 `KnowledgeDocument` `status='PROCESSING'` ORDER BY `updated_at ASC` (qua `findForUpdateSkipLocked` native).
- Với mỗi doc:
  1. Transaction ngắn, readOnly: đọc `id, title, content, updated_at`.
  2. Ngoài transaction: `TextChunker.chunk(title, content, 1200, 150)` → `LlmClient.embed(plainKey, embeddingModel, texts, DOCUMENT)` batch 50.
  3. Transaction: lock row doc (`SELECT ... FROM knowledge_documents WHERE id=? FOR UPDATE`). Nếu `updated_at` đã đổi → skip (ghi log INFO). Else: xóa chunks cũ (native), insert chunks mới, update doc `status='INDEXED'`, `chunk_count`, `indexed_embedding_model = embeddingModel@dim`, `indexed_at`, xóa `error_message`. Flush.
  4. Sau commit: `VectorIndex.replaceDocument(docId, chunks)`.
- Lỗi Gemini → `status='ERROR'`, `error_message="Gemini từ chủ yêu cầu"` (KHÔNG log message từ Gemini).
- Catch all → log ERROR `AI_INDEX_FAILED`, không ném (ADR-0007).

`AiIndexJobIT.java` (template từ `PendingAccountCleanupIT`):
- Tạo 2 doc `status='PROCESSING'` bằng SQL; mock `LlmClient.embed` trả vectors fake. Gọi `job.run()`. Assert: cả 2 `status='INDEXED'`, `chunk_count > 0`, `knowledge_chunks` có rows, `vectorIndex.search` trả hit.
- Test reprocess khi đổi embedding model: set `ai_settings.embedding_model='gemini-embedding-001@1536'` (giả dim) → tất cả doc `status='PROCESSING'` → job re-embed với dim mới.
- Test tài liệu bị xóa/sửa giữa chừng: thay đổi `updated_at` sau khi job đọc nhưng trước khi update → skip.
- Test không có key → job log INFO, không throw.

**Step 4.3: ChatService + PublicChatController**

`ChatService.java`:
```java
@Service
public class ChatService {
    public ChatResponse chat(ChatRequest req, String clientIp) {
        // 1. Rate limit
        if (!rateLimiter.tryAcquireIp(clientIp))
            throw new RateLimitExceededException("Bạn đã hỏi quá nhiều. Thử lại sau 1 phút.");
        if (rateLimiter.isTotalDailyExceeded())
            throw new AiUnavailableException("Trợ lý tạm ngưng trong ngày. Vui lòng quay lại sau.");

        // 2. Check ready
        AiConfig config = configService.getConfig();
        if (!config.apiKeyConfigured() || config.chatModel() == null
            || !keyCipher.encryptionReady() || chunkRepository.countByEmbeddingModel(
                config.embeddingModel() + "@" + config.embeddingDimensions()) == 0)
            throw new AiUnavailableException("Trợ lý AI chưa sẵn sàng.");

        // 3. Decrypt key (chỉ trong scope method này)
        String plainKey = keyCipher.decrypt(config.storedCiphertext(), config.apiKeyLast4()).plain();

        // 4. Embed query
        List<float[]> qVecs = llmClient.embed(plainKey, config.embeddingModel(),
            List.of(req.message()), LlmClient.EmbeddingPurpose.QUERY);
        float[] qVec = qVecs.get(0);

        // 5. Search
        List<Hit> hits = vectorIndex.search(qVec, config.embeddingModel() + "@" + config.embeddingDimensions(),
            config.embeddingDimensions(), config.retrievalTopK(), 0.5);

        // 6. Build prompt
        String sys = promptBuilder.buildSystemInstruction(config.systemPrompt());
        List<Content> contents = promptBuilder.buildContents(
            historyToContents(req.history()), req.message(), hits);

        // 7. Generate
        LlmClient.GenerateResult gen = llmClient.generate(plainKey, config.chatModel(),
            new LlmClient.GenerateRequest(sys, contents, config.temperature().doubleValue(),
                config.maxOutputTokens(),
                new LlmClient.ResponseSchema("chatResponse", Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "answer", Map.of("type", "string"),
                        "needsVetVisit", Map.of("type", "boolean"),
                        "emergency", Map.of("type", "boolean")),
                    "required", List.of("answer", "needsVetVisit", "emergency")))));

        // 8. Xử lý lỗi an toàn (SAFETY, MAX_TOKENS, JSON hỏng)
        if ("SAFETY".equals(gen.finishReason()) || "MAX_TOKENS".equals(gen.finishReason()) || !isValidJson(gen.answer())) {
            return safeReject();
        }

        // 9. Build sources từ hits (top 3 unique documentId)
        List<ChatSource> sources = hits.stream()
            .collect(Collectors.toMap(Hit::documentId, h -> h, (a,b) -> a, LinkedHashMap::new))
            .values().stream().limit(3)
            .map(h -> new ChatSource(h.documentId(), h.title(), h.category()))
            .toList();

        // 10. Log an toàn (KHÔNG message/answer) — Review Focus 6
        log.info("AI chat: {}ms, tokens={}, chunks={}, vetVisit={}, emergency={}",
            processingMs, gen.usage().totalTokens(), hits.size(), gen.needsVetVisit(), gen.emergency());

        return new ChatResponse(gen.answer(), gen.needsVetVisit(), gen.emergency(), sources);
    }

    private ChatResponse safeReject() {
        return new ChatResponse(
            "Xin lỗi, mình chưa trả lời được câu này. Bạn nên đưa bé đến chi nhánh PetCare gần nhất để bác sĩ kiểm tra.",
            true, false, List.of());
    }
}
```

`PublicChatController.java`:
```java
@RestController
@RequestMapping("/api/public/ai")
public class PublicChatController {
    @PostMapping("/chat")
    public ApiResponse<ChatResponse> chat(@Valid @RequestBody ChatRequest req) {
        // IP lấy trong service qua ClientIpResolver (ADR-0002) — convention 02: controller không nhận HttpServletRequest
        return ApiResponse.ok(chatService.chat(req));
    }
}
```

`ChatService.java` — dùng `ClientIpResolver` đã có:
```java
private final ClientIpResolver clientIpResolver;
// ...
public ChatResponse chat(ChatRequest req) {
    String clientIp = clientIpResolver.currentClientIp();
    // ... (như code trong plan)
}
```
(Xem pattern `NotificationOutboxJob` hoặc `AccountLockService` đã dùng `ClientIpResolver`.)

`ChatServiceTest.java` (mock `LlmClient`, `VectorIndex`, `ApiKeyCipher`, `ChatRateLimiter`):
- 200 với sources.
- Gemini SAFETY → câu từ chối chuẩn, needsVetVisit=true.
- Rate limit IP vượt → 429.
- Không có key → 503.
- Không có chunks → 503.
- Lỗi Gemini HTTP 500 → 503 (log WARN, không log key).
- Verify: `Mockito.verify(log, never()).info(anyString(), contains("AIza"))`.

`PublicChatIT.java` + `RateLimitIT.java`:
- Test end-to-end qua HTTP, mock `LlmClient`.
- 11 lần gọi liên tiếp từ 1 IP → lần thứ 11 là 429.
- 1 IP 100 lần + 1 IP khác → IP thứ 2 vẫn 200.

**Step 4.4: application.yml + application-test.yml**

`application.yml`:
```yaml
app:
  jobs:
    ai-index:
      cron: "0/10 * * * * *"   # mỗi 10 giây
  ai:
    key-encryption-secret: ${AI_KEY_ENCRYPTION_SECRET:}
```

`application-test.yml`:
```yaml
app:
  jobs:
    ai-index:
      cron: "-"  # tắt job trong test
```

**Step 4.5: Chạy test → xanh**

```bash
cd BE && mvn clean verify -Dtest='KnowledgeIngestServiceTest,ChatServiceTest,AiIndexJobTest,KnowledgeDocumentIT,PublicChatIT,AiIndexJobIT,RateLimitIT' -DfailIfNoTests=false
# Expect: BUILD SUCCESS

# Full regression
cd BE && mvn clean verify
# Expect: 2914 unit + 770 IT cũ + ~200 unit + ~50 IT mới = BUILD SUCCESS
```

**Step 4.6: Commit (nếu user cho phép)**

```bash
git add BE/src/main/java/com/petcare/module/ai/ \
        BE/src/main/resources/application.yml \
        BE/src/main/resources/application-test.yml
git commit -m "BE: module ai — KnowledgeIngest (5 ep) + ChatService (1 public) + AiIndexJob (BR-AI-02..05)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
```

---
