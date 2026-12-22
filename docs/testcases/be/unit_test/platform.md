# Unit test — module platform (hạ tầng chung)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 295 | 295 | 0 | 0 | 0 | 20 | 4.4 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 87.1% |
| Branch Coverage (tầng nghiệp vụ) | 80.6% |
| Edge Case Coverage (chỉ báo) | 77.3% |
| Business Rule Coverage (mã BR có unit test) | không có mã BR riêng |
| Test Reliability (test pass) | 100.00% (295/295), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **84.3%** = không có BR: chia lại trọng số 20/20/20/10 trên 70 → 0,286×87.1 + 0,286×80.6 + 0,286×77.3 + 0,143×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| audit | 99.0% | 93.9% | 62/66 | 99.2% | 100.0% |
| cache | 76.7% | 65.1% | 84/129 | 79.5% | 86.0% |
| config | 81.1% | 90.6% | 29/32 | 82.6% | 76.1% |
| exception | 93.0% | 70.8% | 17/24 | 96.0% | 91.5% |
| fsm | 100.0% | 100.0% | 4/4 | 100.0% | 100.0% |
| metrics | 100.0% | 100.0% | 8/8 | 100.0% | 100.0% |
| model | 75.0% | n/a | 0/0 | 64.3% | 54.5% |
| security | 96.8% | 94.9% | 75/79 | 98.2% | 94.3% |
| sequence | 11.1% | 0.0% | 0/4 | 6.6% | 33.3% |
| **Cả module** | 87.1% | 80.6% | 279/346 | 88.5% | 87.3% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| RedisVersionedCache | cache | 78.6% | 283 | 62/106 |
| OpenApiConfig | config | 57.9% | 90 | - |
| DocumentCodeGenerator | sequence | 6.6% | 57 | 0/4 |
| ApiResponse | model | 0.0% | 40 | - |
| RedisVersionedCache.PendingBumps | cache | 0.0% | 17 | - |
| GlobalExceptionHandler | exception | 96.5% | 12 | 15/22 |

## 4. Business Rule coverage

Module không có mã `BR-…` riêng: luật nằm ở ADR và đặc tả tầng 3 (`docs/08`, `docs/09`), hoặc dùng chung mã BR-BH/BR-TG/BR-LT của module khác. Không đo được BR coverage theo mã; xem phần Edge case và nhánh ở trên.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 295 lượt chạy) | 164 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 178 (1.09 / test) |
| `@ParameterizedTest` | 21 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 141 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 4 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 67 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- `RedisVersionedCacheBreakerTest` dùng latch chờ 5 s cho kịch bản stall; `SecurityConfigTest:153` dùng `Instant.now()`; `JobMetricsCoverageTest` quét classpath (1,5 s).
- Test chậm nhất: `JobMetricsCoverageTest.everyScheduledJobRecordsItsOutcome` 1.7 s; `RedisClientConfigTest.withoutTheConfigLettuceQueuesCommandsWhileDisconnected` 0.6 s; `RedisVersionedCacheBreakerTest.incrTimeoutMarksGroupWithoutOpening` 0.4 s.

## 7. Nhận xét và việc nên làm

- Hạ tầng dùng chung: line 87 %, nhánh 80,6 %. `RedisVersionedCache` 79 % (62/106 nhánh) — vừa sửa ở 2 commit gần đây nên có `RedisVersionedCacheBreakerTest`.
- `DocumentCodeGenerator` 6,6 % (0/4 nhánh) — sinh mã chứng từ không đứt số (ADR-0107), nên có ít nhất một test tầng unit hoặc đảm bảo IT cover.
- `PetcareApplicationTests.contextLoads` là test Spring + Testcontainers nằm trong Surefire: **đỏ khi Docker tắt** (xem tổng quan).
