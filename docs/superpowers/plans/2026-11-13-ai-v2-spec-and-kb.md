# AI v2 — Plan giai đoạn 1: đặc tả, tài liệu và nạp kho tri thức `docs_RAG`

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Đưa repo về trạng thái "đặc tả AI v2 đã viết (Proposed), kế hoạch đã ghi vào `time.md`, kho tri thức `docs/docs_RAG` đã nạp vào DB demo ở trạng thái `DRAFT`", rồi **dừng chờ Hiến duyệt** trước khi viết mã Phase 1–4.

**Architecture:** Không đổi nền (PostgreSQL + pgvector + Gemini, module `ai` sau AI-7 `d13d1fa`). Giai đoạn này chỉ sửa tài liệu (`07`, 3 ADR Proposed, `time.md`, `06`, `INDEX`) và thêm **một script nạp** đi qua UC93 (API thật, không SQL), tái dùng phần HTTP của `BE/scripts/ai-kb/load-demo-kb.mjs`. Mã BE/FE của v2 (nạp file `.docx/.pdf`, ngữ cảnh thú, kiến thức chung) nằm ở các plan sau, mỗi phase một plan, chỉ bắt đầu sau khi spec được duyệt.

**Tech Stack:** Spring Boot (module `ai`), PostgreSQL 17 + pgvector, Gemini (`gemini-3.1-flash-lite`, `gemini-embedding-001` 768), Node script (`.mjs`) gọi API, Python `D:/Do-an/.c2-tmp/t77d2/E.py` để sửa file giữ CRLF/LF.

**Spec:** `D:/Do-an/.c2-tmp/final2/ai-v2-plan.md` (kế hoạch khung 13/11) + bản prompt Hiến dán 13/11 đã sửa 12 điểm (ghi lại ở mục "Quyết định đã chốt" dưới đây) + `docs/docs_RAG/00_governance/*` (chính sách KB của chính bộ tài liệu).

## Trạng thái thực tế (cập nhật 13/11/2026 16:30)

| Task | Trạng thái | Ghi chú |
|---|---|---|
| 0 Push AI-7 | **CHƯA** | Chờ Hiến nói "push". `dev` ahead 2: `d13d1fa` (AI-7), `70492d6` (docs_RAG). Tin nhắn ADR `msg-be-adr-ai-12-11.md` chưa gửi. |
| 1 docs_RAG vào git + README ánh xạ | XONG | Hiến gộp Task 1–6 vào MỘT commit `70492d6` (plan nói mỗi task một commit). |
| 2 Script nạp `load-docs-rag.mjs` | XONG | Test 15/15 (ban đầu 9). Đã nạp và xuất bản 21 tài liệu ở DB 5433 (xem ghi chú Step 6); 28 `PUBLISHED`, 52 đoạn `INDEXED`. Phần `--publish-demo` / `--archive-superseded` CHƯA commit. |
| 3 `time.md` T88–T93 | XONG | Đã sửa tiếp sau đó (T88, T89, T92 trạng thái); phần sửa tiếp CHƯA commit. |
| 4 `docs/07` v2 Proposed | XONG | Đã sửa tiếp (BR-AI-29/33 "đã cài", V52 → V53); CHƯA commit. |
| 5 ADR 0134–0136 + INDEX + overview | XONG | Vẫn **Proposed**; Hiến duyệt D2 của 0136 (13/11). Mục "Đã cài ở T89 / T92" thêm sau; CHƯA commit. |
| 6 `docs/06` interface đề xuất | XONG | Chờ Dũng (content, I-1 mở rộng, I-11, I-12) và Mạnh xác nhận. |
| 7 Báo cáo Checkpoint 2 | XONG | `ai-v2-spec-review.md`; tin nhắn `msg-be-ai-v2-13-11.md` CHƯA gửi. |

**Việc đã làm NGOÀI plan này (Hiến ra lệnh "làm đi" sau khi duyệt hướng), đều CHƯA commit, chung script `D:/Do-an/.c2-tmp/final2/ai-v2-t89-commit.sh` (46 file, một commit, không push):**

- **T89 nạp file** `.md/.txt/.docx/.pdf`: `POST /api/ai/documents/import` (JSON base64, trần 2 MB hằng), nút "Nạp từ file" ở `/admin/ai`, ai-v1 #14 (parity ghim 200 → 201).
- **T92 lát cắt kiến thức chung** (BR-AI-33): công tắc `ai.chat.general_knowledge_enabled` (V52, mặc định `false`; hiện **BẬT** ở DB 5433), lời nhắc v2 `{inScope, answer}`, lớp lời chào, lớp từ khóa y khoa. Chưa có `category`, `sourceType`, cột log.
- Kiểm: BE unit 6107 xanh, IT nhóm `ai` 145 xanh, Vitest 230 file / 5253 ca xanh, 20 đột biến bị bắt; thử thật 18 câu qua BE 8082.

**Đã làm 14/11 (chưa commit, `t90-commit.sh`):** T90 (đồng bộ bài viết ST22 + I-12, đường BUSINESS giá / chi nhánh, `sourceType`, V53, FSM #8; kiểm: unit 6174, IT 1355, Vitest 5253, 22 đột biến, 12 câu thật trên 5433, công tắc business đã tắt lại; chi tiết ADR-0134 "Đã cài ở T90").

**Chưa làm:** T91 (ngữ cảnh thú + Gemini trả phí), T93 (FE nhãn nguồn), bộ đo v2 (~85 câu), đo lại baseline 43 câu trên kho 28 tài liệu, khóa `pet_context_enabled`, `risk_level` / topic mới, `intent` / `used_pet_context` (nợ sang V54).

**Chờ Hiến:** chạy `ai-v2-t89-commit.sh`; ra lệnh push (Task 0); gửi 2 tin nhắn cho Mạnh, Dũng; duyệt nội dung ADR 0134–0136; billing Gemini + 5–6 điểm xác minh của ADR-0135; quyết bật hay tắt công tắc kiến thức chung trước khi đo baseline.

---

## Global Constraints

- Tiếng Việt trong mọi tài liệu và thông điệp commit; không emoji trong FE.
- **Không viết mã BE/FE của v2 trong plan này.** Chỉ script nạp + tài liệu.
- Số giữ chỗ: ADR **0134, 0135, 0136** (chưa tồn tại, tạo mới ở `Proposed`); Flyway **V52** (V49 chừa BE-2, V51 dành cho gỡ khiếu nại T70). Không tạo file migration ở plan này. **[Cập nhật 13/11 chiều: V52 ĐÃ DÙNG cho công tắc `ai.chat.general_knowledge_enabled` ở T92 và đã chạy trên DB 5433, không sửa nữa; phần còn lại của AI v2 sang V53.]**
- Mã BR mới từ **BR-AI-29** (26–28 đã dùng). BR-AI-01, 04, 13, 25 được **sửa phần phạm vi nguồn**, không nới BR-AI-02, 03, 06, 12, 28.
- FSM #13 giữ `DRAFT / PUBLISHED / ARCHIVED` (CHECK V34). "VERIFIED" của `docs_RAG` ánh xạ = `PUBLISHED` có `reviewer_name` + `reviewed_on`. Không thêm `PENDING_REVIEW/REJECTED/EXPIRED` vào DB.
- Q2 vẫn **mở**: mọi chỗ nhắc KB demo giữ nhãn "người rà soát giả định". Script nạp `docs_RAG` **không** xuất bản; nạp `DRAFT`, không `reviewerName`.
- Không ghi DB demo 5433 khi chưa có lệnh rõ của Hiến; khi ghi, thêm dòng vào `D:/Do-an/.c2-tmp/SHARED-CHANGES.md` (hoặc file SHARED-CHANGES đang dùng của phiên ghép API). Không đụng 5434.
- Không in `.env`, không ghi khóa Gemini ra file/log/chat.
- Một commit cho mỗi task, không `Co-Authored-By`, không push trừ Task 0 (Hiến ra lệnh).
- Sửa file `.md` bằng `E.py` (giữ CRLF/LF). File lớn (`07`, `time.md`) đọc theo mục, không đọc cả file.

## Quyết định đã chốt (Hiến, 13/11/2026) — plan này lấy làm căn cứ

1. Thứ tự: nạp file + mở rộng kho → ngữ cảnh thú (sau khi có gói trả phí) → kiến thức chung có kiểm soát (công tắc, mặc định tắt) → đánh giá.
2. Câu ngoài lĩnh vực thú cưng vẫn `OUT_OF_SCOPE`. Khi kho không có đáp án và câu là chăm sóc thú cưng an toàn: cho dùng kiến thức chung kèm lưu ý (chỉ khi công tắc bật).
3. File nạp vào phải qua người rà soát như tài liệu gõ tay.
4. Hybrid RAG chỉ làm nếu số đo cho thấy cần.
5. Giá dịch vụ / chi nhánh lấy từ DB, không vào KB.

## Review Focus

1. **`docs_RAG` có `topic` không ánh xạ được vào enum DB** (21 giá trị tự do so với 6 giá trị `CARE/NUTRITION/BEHAVIOR/HYGIENE/VACCINATION/CLINIC_INFO`): script phải **dừng và liệt kê** file lệch, không tự đoán. Test: Task 2 step 2 (bảng ánh xạ đủ 21 giá trị; giá trị lạ → exit 2).
2. **Chạy script hai lần tạo bản sao trùng** (title là khóa idempotent; `docs_RAG` có title trùng nhau?): Task 2 step 5 kiểm `document_id` duy nhất và title duy nhất trước khi gọi API.
3. **Nội dung HIGH (cấp cứu, ngộ độc, sơ cứu) bị chatbot trả như lời khuyên điều trị** nếu ai đó xuất bản nhầm: script không xuất bản; Task 2 ghi `risk_level` vào `sourceNote` để người rà soát thấy; ADR-0134 đề xuất cột `risk_level` (V52) để chính sách sau này lọc.
4. **Push AI-7 kéo theo file ngoài phạm vi** (`docs/payment-gateway-setup.md` chưa commit, `docs/docs_RAG/` chưa theo dõi): Task 0 kiểm `git diff origin/dev..HEAD --stat` chỉ có file của `d13d1fa` và working tree không được stage gì trước push.
5. **Sửa `07` làm lệch hợp đồng `ai-v1` đã sinh** (parity so từng mô tả): plan này **không** sửa `m_ai.py`/`ai-v1.yaml`; thay đổi hợp đồng chỉ mô tả trong ADR-0134/0136 mục "Hợp đồng" và làm ở plan Phase 1/3 cùng mã. Task 4 step kiểm `git diff --stat docs/api` rỗng.

---

### Task 0: Đẩy AI-7 lên `origin/dev` (cần Hiến ra lệnh rõ) — **CHƯA LÀM: chờ Hiến nói "push"** (13/11 16:30: `dev` ahead 2, gồm `d13d1fa` AI-7 và `70492d6` docs_RAG)

**Files:** không sửa file.

**Interfaces:** Produces: `origin/dev` = `d13d1fa`; các task sau đều sửa `07`/`time.md`/`adr/INDEX.md` chung với Mạnh, Dũng.

- [ ] **Step 1: Kiểm trạng thái**

Run: `cd /d/Do-an/Pet-care-new && git fetch --quiet && git status -sb | head -3 && git log --oneline origin/dev..HEAD && git diff --stat origin/dev..HEAD | tail -1`
Expected: `## dev...origin/dev [ahead 1]`; đúng một commit `d13d1fa AI-7: ...`; stat 21 file (danh sách trong `.c2-tmp/final2/ai7-commit.sh`). Nếu `ahead` ≠ 1 hoặc có `behind`: DỪNG, báo Hiến.

- [ ] **Step 2: Kiểm index trống và không có merge dở**

Run: `git diff --cached --name-only | wc -l; test -e .git/MERGE_HEAD && echo MERGE-DO || echo ok`
Expected: `0` và `ok`.

- [ ] **Step 3: Push (chỉ khi Hiến đã nói "push")**

Run: `git push origin dev`
Expected: `d13d1fa` xuất hiện ở `git log origin/dev -1`. Không `--force`.

- [ ] **Step 4: Gửi tin nhắn ADR**

Đưa Hiến nội dung `D:/Do-an/.c2-tmp/final2/msg-be-adr-ai-12-11.md` để gửi Mạnh, Dũng (đã cập nhật phương án A).

---

### Task 1: Đưa `docs/docs_RAG` vào git và ghi nhận trạng thái

**Files:**
- Commit mới: `docs/docs_RAG/**` (26 file, 112 KB, hiện `??`)
- Modify: `docs/docs_RAG/README.md` (thêm 1 đoạn "Ánh xạ vào hệ thống")

**Interfaces:** Produces: thư mục nguồn chuẩn cho Task 2; bảng ánh xạ ở README là **nguồn sự thật** script đọc theo.

- [x] **Step 1: Thêm vào README mục "Ánh xạ vào UC93 của Pet Care" (bằng `E.py`, chèn trước "## Ghi chú phạm vi")**

Nội dung bắt buộc có:
- Bảng `topic` frontmatter → `DocumentTopic`: `basic_care, dog_care, cat_care, puppy_care, kitten_care, senior_care, adoption, travel, multi_pet_household, family_safety, cat_environment, emergency_triage, first_aid, poisoning_safety → CARE`; `nutrition, weight_management → NUTRITION`; `dog_behavior → BEHAVIOR`; `grooming_skin, dental_care → HYGIENE`; `vaccination, parasite_prevention → VACCINATION`. (21 giá trị, đủ.) Ghi rõ: "CARE là ánh xạ tạm cho nhóm an toàn/cấp cứu; ADR-0134 đề xuất thêm `SAFETY` và `LIFESTYLE` ở V52."
- `species`: `[dog] → DOG`, `[cat] → CAT`, `[dog, cat] → ALL`.
- Trạng thái: `DRAFT/PENDING_REVIEW` của file → `DRAFT` trong DB; `VERIFIED` + `review.approved: true` → `PUBLISHED` với `reviewer_name = review.reviewer_name`, `reviewed_on = review.reviewed_at`. `REJECTED/EXPIRED` → không nạp (đã nạp thì lưu trữ tay qua UC93).
- `sourceNote` = `[docs_RAG <document_id> v<version> <risk_level>] <source_urls nối bằng " ; ">`, cắt 500 ký tự.
- `keywords`, `life_stage`, `valid_from/until`: **không có cột**, không nạp; ADR-0134 ghi là nợ.
- Thư mục `00_governance/`, `README.md`, `manifest.json`: không nạp.

- [x] **Step 2: Kiểm `document_id` và `title` duy nhất**

Run: `cd docs/docs_RAG && grep -h "^document_id:" 0[1-6]_*/*.md | sort | uniq -d; grep -h "^title:" 0[1-6]_*/*.md | sort | uniq -d`
Expected: cả hai rỗng. Nếu không rỗng: sửa frontmatter file trùng (đổi `document_id`/`title`), ghi vào README.

- [x] **Step 3: Commit**

```bash
git add -- docs/docs_RAG
git commit -m "docs(ai): thêm kho tri thức nguồn docs_RAG (26 file, toàn bộ DRAFT, chưa có người rà soát) và bảng ánh xạ frontmatter sang UC93"
```

---

### Task 2: Script nạp `docs_RAG` qua UC93 ở trạng thái `DRAFT`

**Files:**
- Create: `BE/scripts/ai-kb/kb-http.mjs` (tách từ `load-demo-kb.mjs`: đăng nhập SUPER_MANAGER đọc mật khẩu từ `FE/scripts/seed-dev/README.md`, `GET/POST` JSON, liệt kê tài liệu theo trang)
- Modify: `BE/scripts/ai-kb/load-demo-kb.mjs` (import từ `kb-http.mjs`, hành vi không đổi)
- Create: `BE/scripts/ai-kb/load-docs-rag.mjs`
- Create: `BE/scripts/ai-kb/load-docs-rag.test.mjs` (Node `node:test`, chỉ kiểm hàm thuần: parse + map; không gọi mạng)

**Interfaces:**
- Consumes: ai-v1 #5 `GET /api/ai/documents?q=&page=&size=` (lọc theo tiêu đề), #6 `POST /api/ai/documents` body `CreateAiDocumentRequest {title, topic, species, content, sourceNote, reviewerName?, reviewedOn?}`; bảng ánh xạ ở `docs/docs_RAG/README.md` (Task 1).
- Produces: `export function parseRagDoc(raw: string, file: string): {documentId, title, topic, species, riskLevel, version, status, approved, sourceUrls: string[], content}`; `export function toCreateRequest(doc): CreateAiDocumentRequest | {skip: string}`; CLI `node BE/scripts/ai-kb/load-docs-rag.mjs [--api http://localhost:8082] [--dry-run]`; mã thoát `0` xong, `2` dữ liệu lệch (topic lạ, trùng, quá 20 000 ký tự), `3` API lỗi. Ghi `D:/Do-an/.c2-tmp/ai-kb/docs-rag-map.json` (`document_id → id`).

- [x] **Step 1: Viết test đỏ `load-docs-rag.test.mjs`**

```js
import test from 'node:test'; import assert from 'node:assert/strict';
import { parseRagDoc, toCreateRequest, TOPIC_MAP } from './load-docs-rag.mjs';
test('frontmatter dạng khối và dạng inline đều đọc được', () => {
  const d = parseRagDoc(readFileSync('docs/docs_RAG/04_health_prevention/VACCINATION_OVERVIEW.md','utf8'), 'x');
  assert.equal(d.documentId, 'PET-HEALTH-001'); assert.equal(d.riskLevel, 'HIGH'); assert.equal(d.approved, false);
  assert.deepEqual(d.species, ['dog','cat']); assert.ok(d.content.startsWith('# Tổng quan vaccine'));
});
test('ánh xạ topic/species đúng bảng README', () => {
  const r = toCreateRequest({...base, topic:'vaccination', species:['dog','cat'], status:'DRAFT', approved:false});
  assert.equal(r.topic, 'VACCINATION'); assert.equal(r.species, 'ALL'); assert.equal(r.reviewerName, undefined);
  assert.match(r.sourceNote, /^\[docs_RAG PET-HEALTH-001 v1 HIGH\] https:\/\/avma/);
});
test('topic lạ thì không đoán', () => { assert.throws(() => toCreateRequest({...base, topic:'blockchain'}), /topic/); });
test('21 topic của docs_RAG đều có trong TOPIC_MAP', () => { for (const t of TOPICS_IN_REPO) assert.ok(TOPIC_MAP[t], t); });
test('REJECTED/EXPIRED bị bỏ qua', () => { assert.ok(toCreateRequest({...base, status:'REJECTED'}).skip); });
test('VERIFIED + approved mới có reviewer', () => {
  const r = toCreateRequest({...base, status:'VERIFIED', approved:true, reviewerName:'BS. A', reviewedAt:'2026-12-01'});
  assert.equal(r.reviewerName, 'BS. A'); assert.equal(r.reviewedOn, '2026-12-01');
});
test('sourceNote cắt 500', () => { const r = toCreateRequest({...base, sourceUrls: Array(40).fill('https://x.y/'+'a'.repeat(30))}); assert.ok(r.sourceNote.length <= 500); });
```
(`TOPICS_IN_REPO` = 21 giá trị liệt kê cứng trong test, lấy từ lệnh grep ở Task 1.)

- [x] **Step 2: Chạy test, phải đỏ**

Run: `cd /d/Do-an/Pet-care-new && node --test BE/scripts/ai-kb/load-docs-rag.test.mjs`
Expected: FAIL `Cannot find module './load-docs-rag.mjs'`.

- [x] **Step 3: Tách `kb-http.mjs` từ `load-demo-kb.mjs`; viết `load-docs-rag.mjs`**

Quy tắc trong mã: chỉ đọc `docs/docs_RAG/0[1-6]_*/*.md`; frontmatter hỗ trợ cả `review:` dạng khối YAML và dạng `{approved: false, ...}` một dòng (hai dạng đều có trong bộ); idempotent theo **title** (`GET ?q=<title>` rồi so bằng chính xác); `--dry-run` in `document_id | topic → enum | species → enum | risk | <n> ký tự | DRAFT`; nếu bất kỳ file nào lệch thì in tất cả rồi `exit 2`, không gọi POST nào. Không `ST22` chờ: tài liệu `DRAFT` không nạp chỉ mục.

- [x] **Step 4: Test xanh + `load-demo-kb.mjs --dry-run` vẫn chạy**

Run: `node --test BE/scripts/ai-kb/load-docs-rag.test.mjs && node BE/scripts/ai-kb/load-demo-kb.mjs --dry-run | tail -3`
Expected: 7 pass; dry-run cũ vẫn in 29 dòng.

- [x] **Step 5: Dry-run thật trên `docs_RAG`**

Run: `node BE/scripts/ai-kb/load-docs-rag.mjs --dry-run`
Expected: đúng **21** dòng (26 md − 4 governance − README), 0 dòng lệch, exit 0. (Body lớn nhất đo được 2 438 ký tự, dưới 20 000.)

- [x] **Step 6 (GATE — cần Hiến cho phép ghi DB demo 5433):** nạp thật _(đã chạy 13/11 12:11: id 35–55 `DRAFT`. Sau đó Hiến chọn phương án B nên đã XUẤT BẢN cả 21 bằng `--publish-demo` với người rà soát GIẢ ĐỊNH và lưu trữ 25 tài liệu demo cũ bằng `--archive-superseded`; trái dòng "không xuất bản" của plan này, theo lệnh Hiến)_

Điều kiện: Docker Desktop bật, container `petcare-seed-pg` 5433 chạy, BE 8082 chạy trên 5433 (`start-be-only.ps1`), Redis bật. Run: `node BE/scripts/ai-kb/load-docs-rag.mjs`
Expected: 21 `201`, file `docs-rag-map.json` có 21 khóa; chạy lại lần 2: 0 tạo mới, 21 "đã có". Kiểm: `GET /api/ai/documents?status=DRAFT&size=100` đếm +21. Ghi `SHARED-CHANGES.md`: "13/11 nạp 21 tài liệu DRAFT docs_RAG vào ai_documents (id …–…), chưa xuất bản".

- [x] **Step 7: Commit**

```bash
git add -- BE/scripts/ai-kb/kb-http.mjs BE/scripts/ai-kb/load-demo-kb.mjs BE/scripts/ai-kb/load-docs-rag.mjs BE/scripts/ai-kb/load-docs-rag.test.mjs
git commit -m "ai: script nạp docs_RAG qua UC93 ở trạng thái DRAFT (21 tài liệu, idempotent theo tiêu đề, không xuất bản); tách kb-http.mjs dùng chung với load-demo-kb"
```

---

### Task 3: `docs/time.md` — T88–T93 và mốc

**Files:** Modify `docs/time.md` (mục "Giai đoạn 2": dòng "Trạng thái", bảng Mốc hàng M5c/M5d; mục "### M5c": thêm 6 hàng sau T83).

- [x] **Step 1: Thêm 6 hàng (cột: # | Công việc | Ai | Ngày | Trạng thái | Hiện trạng | Test)**

| # | Công việc | Ai | Ngày | Trạng thái |
|---|---|---|---|---|
| T88 | AI v2: đặc tả (sửa `07` §1.1, §4, §4.6, §5, §8, §10, §11, §13, §14, §16; BR-AI-29…35), 3 ADR Proposed (0134 nạp file + quản trị kho; 0135 ngữ cảnh thú + Gemini trả phí; 0136 kiến thức chung có kiểm soát + nguồn câu trả lời + đánh giá), nạp `docs_RAG` DRAFT | FE-1 | 13–17/11 | IN_PROGRESS |
| T89 | AI v2 P1a: nạp file `.md/.txt/.docx/.pdf` → `MANUAL DRAFT` (ai-v1 #14 multipart), giới hạn kích thước [CFG], V52 (cột `risk_level`, `external_id`, enum topic `SAFETY`, `LIFESTYLE`) | FE-1 | 18–20/11 | NOT_STARTED |
| T90 | AI v2 P1b: nạp bài viết đã xuất bản (I-12, module `content`), đường BUSINESS tất định cho giá dịch vụ / chi nhánh (I-11), mở rộng kho | FE-1 (+BE-2 I-11/I-12) | 20–27/11 | NOT_STARTED |
| T91 | AI v2 P2: Pet Context Builder (I-1 thêm `sex`, `isNeutered`; I-2, I-6), công tắc `ai.chat.pet_context_enabled` mặc định tắt; chỉ bật sau khi Hiến xác minh điều khoản gói trả phí | FE-1 (+BE-2 I-1) | 27/11–04/12 | NOT_STARTED |
| T92 | AI v2 P3+P4: kiến thức chung có kiểm soát (`ai.chat.general_knowledge_enabled` mặc định tắt, JSON `{category, answer}` một lệnh gọi), `sourceType` trong phản hồi và nhật ký, bộ đánh giá 43 + ~85 câu | FE-1 | 04–09/12 | NOT_STARTED |
| T93 | AI v2 FE: form nạp file ở `/admin/ai`, nhãn nguồn và lưu ý ở khung chat, mock `ai.*`, `T57-fe.md`, ma trận G2-AI | FE-1 | 09–10/12 | NOT_STARTED |

Cột Test: ghi tiêu chí đo (T89: file hỏng/quá cỡ bị từ chối, zip bomb `.docx` bị chặn; T91: không lộ thú giữa hai khách; T92: 43 câu với công tắc tắt **giống hệt** baseline; v.v.). Dependency: T89 ← T88 duyệt; T91 ← khóa trả phí; T92 ← T91.

- [x] **Step 2: Sửa dòng "Trạng thái (cập nhật …)" đầu Giai đoạn 2 và bảng Mốc**

Thêm vào hàng M5c: "AI v2 T88–T92"; hàng M5d: "T93 và phần trượt của T92 (Hybrid RAG chỉ nếu đo cần)". Ghi "ngày là ước lượng 13/11, chưa đo khối lượng".

- [x] **Step 3: Kiểm và commit**

Run: `grep -c "^| T8[89] \|^| T9[0-3] " docs/time.md` → `6`.
```bash
git add -- docs/time.md
git commit -m "docs(time): kế hoạch AI v2 T88–T93 (nạp file, kho tri thức, ngữ cảnh thú, kiến thức chung có kiểm soát), ngày ước lượng"
```

---

### Task 4: `docs/07-ai-subsystem.md` — đặc tả v2 (Proposed, chưa cài)

**Files:** Modify `docs/07-ai-subsystem.md` các mục: §0 (một dòng "v2 Proposed 13/11"), §1.1, §4.1 (BR-AI-01, 04), §4.3 (BR-AI-13 + BR-AI-29, 30), §4.4/4.5 (BR-AI-31…35), §4.6, §5.2, §5.4, §8, §10, §11, §13, §14.2, §16.

**Interfaces:** Produces mã BR và tên [CFG] mà ADR (Task 5) và plan Phase 1–4 dùng:

| Mã | Tên | Nội dung cốt lõi (một câu, viết đủ trong `07`) |
|---|---|---|
| BR-AI-01 (sửa) | Phạm vi | Thêm vế: khi [CFG] `ai.chat.general_knowledge_enabled = 1`, câu chăm sóc thú cưng không có đoạn đạt ngưỡng được trả bằng kiến thức chung kèm lưu ý (BR-AI-33); ngoài lĩnh vực vẫn `OUT_OF_SCOPE`. |
| BR-AI-04 (sửa) | Truy hồi | "Không đoạn nào đạt ngưỡng thì không gọi LLM" chỉ còn đúng khi công tắc tắt; khi bật, đi tiếp sang BR-AI-33. τ, K giữ nguyên. |
| BR-AI-13 (sửa) | Nguồn tri thức | Thêm: `MANUAL` có thể tạo từ file nạp (BR-AI-29) hoặc từ bài viết đã xuất bản (BR-AI-30); giá, chi nhánh **không** vào KB (BR-AI-31). |
| BR-AI-25 (sửa) | Khóa và gói | Quyết định 13/11: chuyển gói trả phí; điều kiện gửi ngữ cảnh thú: Hiến xác minh điều khoản (không mặc định ZDR). Đến lúc đó `ai.chat.pet_context_enabled = 0`. |
| BR-AI-29 | Nạp file | `.md/.txt/.docx/.pdf`, ≤ [CFG] `ai.ingest.max_file_kb` (mặc định 2048, 256–10240), luôn tạo `DRAFT`, không lưu file gốc, > 20 000 ký tự tách theo `##` thành nhiều `DRAFT`, PDF scan ngoài phạm vi, `.docx` kiểm zip bomb. |
| BR-AI-30 | Nguồn và phiên bản | Tài liệu có `external_id`, `risk_level` (V52); bài viết đã xuất bản đồng bộ theo `external_id = ARTICLE-<id>`, bài gỡ/ẩn → lưu trữ như CATALOG_PROTOCOL (ADR-0130 #5). Kho demo vẫn nhãn giả định (Q2). |
| BR-AI-31 | Đường BUSINESS | Ý định "giá / chi nhánh" nhận bằng từ khóa (như BR-AI-26), trả câu mẫu từ I-11; không qua LLM; không có dữ liệu → "chưa có dữ liệu". |
| BR-AI-32 | Ngữ cảnh thú | Chỉ ở `/me/ai/chat`, chỉ khi công tắc bật; khách từ token, kiểm chủ, chọn trường theo ý định; không gửi id, tên thú (che), email, SĐT, bệnh án; không ghi ngữ cảnh vào nhật ký. |
| BR-AI-33 | Kiến thức chung có kiểm soát | 4 nhóm `BUSINESS / PET_CARE / MEDICAL_RISK / OUT_OF_DOMAIN`; LLM trả `{category, answer}` **một lệnh**; cấp cứu và liều vẫn theo luật trước và sau LLM. |
| BR-AI-34 | Nguồn câu trả lời | `sourceType ∈ DATABASE, KNOWLEDGE_BASE, GENERAL_KNOWLEDGE, KNOWLEDGE_BASE_AND_GENERAL, SAFETY` trong phản hồi (tùy chọn, tương thích ngược) và `ai_chat_logs.source_type` (V52). |
| BR-AI-35 | Đánh giá hồi quy | Baseline 43 câu bất biến; công tắc tắt → kết quả phải giống baseline; bộ mở rộng ~85 câu đo cả từ chối sai, bịa, lộ dữ liệu giữa khách. |

[CFG] mới (§4.6, kiểu INT vì `ConfigKey` không có BOOLEAN — kiểm lại `ConfigType`): `ai.chat.general_knowledge_enabled` 0 (0–1), `ai.chat.pet_context_enabled` 0 (0–1), `ai.ingest.max_file_kb` 2048 (256–10240).

- [x] **Step 1: Đọc từng mục trước khi sửa** (`grep -n "^## \|^### " docs/07-ai-subsystem.md`), viết script `E.py` cho từng chỗ; mỗi đoạn thêm mở đầu bằng "**v2 (Proposed 13/11/2026, ADR-013x):**" để phân biệt với phần đã cài.
- [x] **Step 2: §16**: Q1 → đóng ("gói trả phí, chờ Hiến xác minh điều khoản, 13/11"); Q5 → đóng ("có, qua kiểm duyệt, BR-AI-30"); **Q2 giữ mở**.
- [x] **Step 3: Kiểm không chạm hợp đồng và không đổi phần an toàn**

Run: `git diff --stat -- docs/api | wc -l` → `0`; `git diff docs/07-ai-subsystem.md | grep "^-" | grep -c "BR-AI-02\|BR-AI-03\|BR-AI-06\|BR-AI-12\|BR-AI-28"` → `0` (không xóa dòng nào của các BR an toàn).
- [x] **Step 4: Commit**
```bash
git add -- docs/07-ai-subsystem.md
git commit -m "docs(07): đặc tả AI v2 (Proposed): nạp file, quản trị kho, đường BUSINESS, ngữ cảnh thú, kiến thức chung có kiểm soát, nguồn câu trả lời, đánh giá; sửa BR-AI-01/04/13/25, thêm BR-AI-29…35 và 3 khóa [CFG]"
```

---

### Task 5: Ba ADR Proposed + INDEX + system-overview

**Files:**
- Create: `docs/adr/0134-ai-ingest-and-knowledge-governance.md`, `docs/adr/0135-ai-pet-context-and-paid-gemini.md`, `docs/adr/0136-ai-controlled-general-knowledge.md`
- Modify: `docs/adr/INDEX.md` (3 dòng + dòng "Số ADR mới tiếp theo: **0137**"), `docs/INDEX.md` §5 (dòng nhóm AI), `docs/architecture/system-overview.md` (một dòng header-log + §3.2 không đổi vì chưa cài)

**Interfaces:** Consumes mã BR/[CFG] của Task 4. Mỗi ADR theo khuôn các ADR 0130–0133: Trạng thái `Proposed (Hiến duyệt hướng 13/11/2026; nội dung chờ duyệt)`, Bối cảnh, Quyết định (D1…), Phương án đã loại, Hệ quả và rủi ro, Hợp đồng và migration đề xuất, Kiểm thử dự kiến, Câu hỏi chờ Hiến.

- [x] **Step 1: 0134** — D: endpoint `POST /ai/documents/import` (multipart `file`, `topic`, `species`) → `DRAFT`; thư viện đọc: `.docx` = Apache POI `poi-ooxml`, `.pdf` = PDFBox (ghi phiên bản sau khi kiểm `mvn dependency:tree` xung đột); V52: `ai_documents.external_id VARCHAR(100) NULL UNIQUE`, `risk_level VARCHAR(10) NULL CHECK (LOW|MODERATE|HIGH)`, enum `topic` thêm `SAFETY`, `LIFESTYLE`; ánh xạ `docs_RAG` (bảng của Task 1); nợ: `keywords`, `life_stage`, `valid_until`. Phương án loại: trạng thái `PENDING_REVIEW/REJECTED` trong DB (đổi FSM #13 và hợp đồng vì lợi ích nhỏ).
- [x] **Step 2: 0135** — D: `PetContextBuilder` trong `module/ai/chat`, nguồn I-1 (+`sex`, `isNeutered`: sửa `PetQueryApi.PetProfile`, module `customer`, **phải báo Dũng**), I-2, I-6; chọn trường theo ý định; công tắc `ai.chat.pet_context_enabled`; điều kiện bật: mục "Hiến xác minh" liệt kê 5 điểm (loại dịch vụ, điều khoản prompt/response, lưu trữ, billing và trần chi phí, logging). Rủi ro: gửi dữ liệu lên gói free; không ghi ngữ cảnh vào `ai_chat_logs` (CHECK `ck_ai_chat_logs_no_content_for_personal` giữ nguyên).
- [x] **Step 3: 0136** — D: lời nhắc §5.4 đổi đầu ra thành `{category, answer}`; luồng khi công tắc bật; `sourceType` (V52 `ai_chat_logs.source_type`, `intent`, `used_pet_context`); bộ đánh giá: baseline bất biến + `questions-v2.json`; BE đo riêng với `RATE_LIMIT_AI_*` nâng (60 câu/giờ/IP). Phương án loại: thêm lệnh LLM phân loại riêng (p95), hạ τ đồng loạt.
- [x] **Step 4: INDEX và overview** — `docs/adr/INDEX.md`: 3 dòng theo kiểu dòng 0132; đổi "Số ADR mới tiếp theo: **0134**" → **0137** (giữ nguyên phần ngoặc lịch sử, thêm "0134–0136 đã viết: AI v2, Proposed"). `docs/INDEX.md` §5 thêm `0134, 0135, 0136 (AI v2, Proposed)`. `system-overview.md`: một dòng header-log "2026-11-13 — AI v2 đặc tả Proposed (ADR-0134…0136), chưa cài".
- [x] **Step 5: Kiểm và commit**

Run: `ls docs/adr | grep -c "^013[456]"` → `3`; `grep -c "0137" docs/adr/INDEX.md` → `≥1`.
```bash
git add -- docs/adr/0134-ai-ingest-and-knowledge-governance.md docs/adr/0135-ai-pet-context-and-paid-gemini.md docs/adr/0136-ai-controlled-general-knowledge.md docs/adr/INDEX.md docs/INDEX.md docs/architecture/system-overview.md
git commit -m "docs(adr): ADR-0134 nạp file và quản trị kho tri thức, 0135 ngữ cảnh thú và Gemini trả phí, 0136 kiến thức chung có kiểm soát (Proposed); INDEX, kế tiếp 0137"
```

---

### Task 6: `docs/06-module-contracts.md` — interface đọc đề xuất (chưa cài)

**Files:** Modify `docs/06-module-contracts.md` §6b (bảng interface cho `ai`).

- [x] **Step 1: Thêm 3 dòng đánh dấu "đề xuất v2, chờ Dũng/Mạnh"**: I-1 thêm `sex`, `isNeutered` vào `PetQueryApi.PetProfile` (customer, BE-2); I-11 `CatalogQueryApi.findServicePriceByName(String)` / `BranchQueryApi.listActiveBranchesSummary()` (catalog, branch: BE-2); I-12 `ContentQueryApi.listPublishedArticles(since)` + `findArticle(id)` (content: BE-1 hay BE-2 theo chủ sở hữu module `content` — kiểm `docs/06` §1 trước khi ghi).
- [x] **Step 2: Commit**
```bash
git add -- docs/06-module-contracts.md
git commit -m "docs(06): interface đọc đề xuất cho AI v2 (I-1 mở rộng, I-11 giá và chi nhánh, I-12 bài viết), chờ chủ module xác nhận"
```

---

### Task 7: Báo cáo Checkpoint 2 và dừng

**Files:** Create `D:/Do-an/.c2-tmp/final2/ai-v2-spec-review.md`; Create `D:/Do-an/.c2-tmp/final2/msg-be-ai-v2-13-11.md`.

- [x] **Step 1: Viết báo cáo** (mở đầu "Written for: Hiến"): 12 mục theo prompt của Hiến (kiến trúc hiện tại / đề xuất, BR, ADR, hợp đồng, migration V52, Pet Context mapping I-1/I-2/I-6 kèm trường còn thiếu, yêu cầu gói trả phí, bảo mật, test, rủi ro và rollback (công tắc về 0; V52 chỉ thêm cột NULL nên rollback = không dùng), điểm chưa xác minh) + bảng:

| Requirement | Current | Proposed | Impact | Approval |
|---|---|---|---|---|
(một hàng cho mỗi BR sửa/mới ở Task 4 và mỗi ADR)

- [x] **Step 2: Tin nhắn cho Mạnh, Dũng** _(viết xong ở `.c2-tmp/final2/msg-be-ai-v2-13-11.md`; CHƯA gửi, chờ Hiến)_: 3 interface đề xuất, V52 và ADR 0134–0136 giữ chỗ, 21 tài liệu DRAFT đã nạp (nếu Task 2 step 6 đã chạy), yêu cầu phản hồi trước 18/11.
- [x] **Step 3: Danh sách commit, file, việc chưa làm** (Task 0 có push hay không; Task 2 step 6 có chạy hay không).
- [x] **Step 4: DỪNG.** _(đã dừng; Hiến duyệt hướng và ra lệnh "làm đi" nên đã làm tiếp T89 và lát cắt T92 NGOÀI plan này, xem mục Trạng thái)_ Không viết mã Phase 1–4. Chờ Hiến duyệt spec; sau đó viết plan riêng: `2026-11-xx-ai-v2-p1-ingest.md`, `…-p2-pet-context.md`, `…-p3-general-knowledge.md`.

---

## Việc của Hiến song song (không phải mã)

- Ra lệnh push (Task 0) và cho phép ghi DB 5433 (Task 2 step 6).
- Tạo project Gemini có billing + trần chi phí, khóa mới; thu hồi khóa đã dán vào chat; đọc điều khoản dữ liệu gói trả phí (5 điểm ở ADR-0135).
- Quyết Q2 hoặc xác nhận tiếp tục nhãn giả định cho demo. **`docs_RAG` chỉ được xuất bản khi có `reviewer_name`**; muốn demo thì Hiến ra lệnh riêng để xuất bản với người rà soát giả định (script `--publish-demo` là việc của plan Phase 1, không có ở plan này).
- `docs/timeline_petcare_v15.xlsx` và `CLAUDE.md` (ADR kế tiếp 0137, V kế tiếp) tự cập nhật.

## Tự rà (đã làm khi viết)

- Phủ spec: nạp file (T89/0134), kho (T90/0134, Task 1–2), ngữ cảnh thú (T91/0135), kiến thức chung + nguồn + đánh giá (T92/0136), FE (T93), đường BUSINESS (BR-AI-31, I-11). Hybrid RAG: chỉ ghi điều kiện ở 0136, không task.
- Không có bước "TBD": chỗ mở duy nhất là chủ module `content` (Task 6 step 1 có lệnh kiểm).
- Tên dùng nhất quán: `ai.chat.general_knowledge_enabled`, `ai.chat.pet_context_enabled`, `ai.ingest.max_file_kb`, `external_id`, `risk_level`, `source_type`, `parseRagDoc`, `toCreateRequest`, `kb-http.mjs`.
- Review Focus 5 mục đều có bước kiểm (Task 2 step 2/5, Task 1 step 2, Task 0 step 1–2, Task 4 step 3).
