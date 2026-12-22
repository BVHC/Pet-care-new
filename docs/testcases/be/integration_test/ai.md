# Integration test — module ai (FE-1)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 16 | 206 | 206 | 0 | 0 | 33 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 94.1% · điểm nối liên module (`*Api` impl + listener) 100.0% · line toàn module 77.2% | **90.8%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 95.0% · job ST 100.0% · FSM có `*FsmIT` 100.0% | **97.5%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 99.1% · bảng có ca phá ràng buộc DB 80.0% | **95.7%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 50.0%) · endpoint ghi có ca tiêm lỗi / rollback 20.0% | **68.5%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 100.0% · endpoint có ca 400/404/409 70.6% · endpoint có `@Operation` 100.0% | **91.2%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 87.5% | **97.5%** |
| **Điểm tổng hợp** | | 0.20×90.8 + 0.20×97.5 + 0.20×95.7 + 0.15×68.5 + 0.15×91.2 + 0.10×97.5 | **90.5%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 16/17 (94.1%).
  - Chưa IT nào chạy tới: `GET /api/public/ai/products/{}/related`.
- Điểm nối liên module: implementation `*Api` — method public; listener 1/1 (100.0%).
- Line toàn module khi chạy IT: 77.2% (2479/3211 dòng); branch 1132/1907 (59.4%).

| Tầng | Line | Branch |
|---|---|---|
| chat | 642/849 (75.6%) | 385/641 (60.1%) |
| controller | 38/39 (97.4%) | n/a |
| dto | 109/118 (92.4%) | 13/17 (76.5%) |
| entity | 189/189 (100.0%) | 44/68 (64.7%) |
| exception | 6/6 (100.0%) | n/a |
| fsm | 6/7 (85.7%) | n/a |
| job | 98/112 (87.5%) | 14/18 (77.8%) |
| listener | 5/5 (100.0%) | n/a |
| llm | 34/249 (13.7%) | 4/148 (2.7%) |
| repository | 28/30 (93.3%) | 2/2 (100.0%) |
| retrieval | 8/8 (100.0%) | n/a |
| service | 1316/1599 (82.3%) | 670/1013 (66.1%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| RelatedProductService | service | 3.2% | 629 | 0/102 |
| DocumentChunker | service | 58.1% | 200 | 30/62 |
| DocumentFileReader | service | 72.9% | 155 | 44/76 |
| RecommendationService | service | 92.5% | 129 | 117/157 |
| RecoReasonGenerator | service | 76.5% | 71 | 24/39 |
| KnowledgeImportService | service | 77.3% | 57 | 10/22 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC90 | 100% |
| UC91 | 100% |
| UC92 | 75% |
| UC93 | 100% |
| UC94 | 100% |

| Job | ST | IT chạy job hoặc service nó gọi |
|---|---|---|
| ChatLogCleanupJob | ST23 | có |
| KnowledgeIndexJob | ST22 | có |
| RecoEventCleanupJob | ST25 | có |

FSM: `AiDocument` → `AiDocumentFsmIT`.

UC92 (`GET /api/public/ai/products/{productId}/related`, `RelatedProductService`) là UC duy nhất chưa IT nào chạy tới.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `ai_chat_logs` | có | — | có |
| `ai_chunks` | có | — | — |
| `ai_documents` | có | có | có |
| `ai_item_profiles` | có | — | có |
| `ai_reco_events` | có | — | có |

Tầng entity + repository + mapper: 217/219 (99.1%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 16/16 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): AI knowledge → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 5/10 (50.0%).
  - Chưa có: `POST /api/public/ai/chat`, `POST /api/me/ai/chat`, `PUT /api/ai/item-profiles/{}/{}`, `POST /api/ai/documents/import`, `POST /api/me/ai/recommendations/events`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 2/10 (20.0%).
- Lớp IT đa luồng của module: `AiDocumentFsmIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 15/15 (100.0%) (endpoint công khai không tính).
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 12/17 (70.6%).
  - Chưa có: `GET /api/ai/item-profiles`, `POST /api/ai/documents/{}/reindex`, `POST /api/me/ai/recommendations/events`, `GET /api/public/ai/products/{}/related`, `GET /api/ai/reco-stats`.
- Endpoint có `@Operation` (Swagger, convention 10): 17/17 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 206/206 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `AiDocumentFsmIT`, `KnowledgeIndexTriggerIT`.
- Test chậm nhất: `AiDocumentFsmIT.createMakesADraftAtVersion1WithoutIndexingAndWithoutASourceNote` 1.4 s; `KnowledgeIndexTriggerIT.aTransactionThatFailsAtCommitNeverStartsIndexing` 1.2 s; `ItemProfileIT.recommendationsSeeANewProfileImmediatelyBecauseTheCacheIsClearedAfterCommit` 0.8 s.

## 9. Nhận xét và việc nên làm

- Thêm IT cho sản phẩm liên quan (`RelatedProductService`, 629 lệnh chưa chạy): đây là lớp lớn nhất của module mà IT chưa đụng tới.
- 5 endpoint chưa có ca lỗi 400/404/409 (danh sách ở mục 7), trong đó có `POST /api/ai/documents/{id}/reindex` và `POST /api/me/ai/recommendations/events`.
- Chỉ 2/10 endpoint ghi có IT tiêm lỗi để chứng minh rollback (ADR-0130 swap chỉ mục): nên thêm cho import tài liệu và cập nhật item profile.
- Điểm mạnh: mọi bảng AI có IT đọc thẳng DB và 4/5 bảng có ca phá ràng buộc trực tiếp; FSM tài liệu có `AiDocumentFsmIT`; dùng `FakeEmbeddingClient`, không gọi Gemini thật.
