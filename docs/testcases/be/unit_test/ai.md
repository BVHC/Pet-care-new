# Unit test — module ai (FE-1)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 705 | 705 | 0 | 0 | 0 | 47 | 18.3 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 66.9% |
| Branch Coverage (tầng nghiệp vụ) | 64.9% |
| Edge Case Coverage (chỉ báo) | 61.5% |
| Business Rule Coverage (mã BR có unit test) | 80.0% |
| Test Reliability (test pass) | 100.00% (705/705), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **72.7%** = 0,20×66.9 + 0,20×64.9 + 0,30×80.0 + 0,20×61.5 + 0,10×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| chat | 94.8% | 84.8% | 545/643 | 95.4% | 95.5% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 86.4% | 52.9% | 9/17 | 77.0% | 83.0% |
| entity | 55.6% | 75.0% | 51/68 | 67.4% | 60.0% |
| exception | 66.7% | n/a | 0/0 | 62.5% | 66.7% |
| fsm | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| job | 3.6% | 0.0% | 0/18 | 4.7% | 19.0% |
| listener | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| llm | 92.0% | 73.6% | 109/148 | 94.7% | 95.7% |
| repository | 3.2% | 0.0% | 0/2 | 9.6% | 10.0% |
| retrieval | 12.5% | n/a | 0/0 | 28.8% | 25.0% |
| service | 71.3% | 66.0% | 669/1013 | 73.3% | 73.3% |
| **Cả module** | 74.9% | 72.4% | 1383/1909 | 77.6% | 76.0% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| KnowledgeService | service | 0.0% | 911 | 0/102 |
| KnowledgeIndexer | service | 1.4% | 279 | 0/28 |
| ArticleWriter | service | 0.0% | 259 | 0/29 |
| KnowledgeImportService | service | 0.0% | 251 | 0/22 |
| CatalogProtocolWriter | service | 0.0% | 222 | 0/20 |
| RecoEventCleanupJob | job | 2.3% | 173 | 0/4 |

## 4. Business Rule coverage

Mã rule của module: AI. Cách đo: quét tên mã `BR-XX-n` xuất hiện trong các file `*Test.java` (comment, tên test, `DisplayName`). Đây là **xấp xỉ**: test kiểm đúng rule mà không nhắc mã sẽ bị tính thiếu, ngược lại nhắc mã không có nghĩa là phủ hết nhánh của rule.

| Nhóm | Số mã |
|---|---|
| Rule có trong tài liệu (02/07/08/09) | 40 |
| Có unit test nhắc tới | 32 (80.0%) |
| Chỉ IT nhắc tới | 3 |
| Có trong code `main` nhưng không test nào nhắc | 4 |
| Không còn trong code và không test nào nhắc (bỏ/ghi chú) | 1 |

- Chỉ IT: BR-AI-04, BR-AI-13, BR-AI-16
- **Khoảng trống (có trong code, chưa test nào nhắc):** BR-AI-01, BR-AI-02, BR-AI-07, BR-AI-25
- Không dấu vết trong code: BR-AI-35 — có thể là rule đã bỏ, rule thuần giao diện/vận hành hoặc chưa cài — cần đối chiếu `docs/02`.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 705 lượt chạy) | 490 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 414 (0.84 / test) |
| `@ParameterizedTest` | 37 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 828 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 11 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 362 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- `GeminiClientTest` dùng `Thread.sleep` để giả lập provider chậm (test timeout thật ~2,5 s); `DocumentExtractorTest` dùng thread + `CountDownLatch.await(3 s)` — đều có chặn thời gian nên có thể đỏ giả khi máy quá tải. Không có `Instant.now()` trần.
- Test chậm nhất: `GeminiClientTest.slowProviderIsATimeoutAtTheConfiguredSeconds` 2.5 s; `ChatLogCleanupPropertiesTest.defaultsFromApplicationYml` 1.7 s; `DocumentExtractorTest.aTaskPastTheDeadlineIsRejectedWith400AndInterruptedInsteadOfWaitedFor` 1.0 s.

## 7. Nhận xét và việc nên làm

- Tầng truy hồi tri thức gần như chưa có unit test: `KnowledgeService` (0 %, 102 nhánh), `KnowledgeIndexer`, `ArticleWriter`, `KnowledgeImportService` đều ~0 %. Các phần này nói chuyện với DB/pgvector nên có thể được IT (`AiItSupport`) phủ — báo cáo này chưa đo IT.
- Luồng chat/guard/provider được test dày (705 test, 37 `@ParameterizedTest`), nên 3 điểm mạnh là `chat`, `llm`, `guard`.
- BR-AI còn 4 mã có trong code mà không có test nào nhắc tên (xem bảng), 3 mã chỉ có ở IT.
