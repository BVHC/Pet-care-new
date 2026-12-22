# Unit test — module payment (BE-2)

> Chạy lại ngày 21/12/2026 trên nhánh `manh` @ `5cdb6a2d` (+ test mới chưa commit), `mvn test` (Surefire) + JaCoCo 0.8.13. Lần này chỉ **thêm / mở rộng file `*Test.java`** của inventory, content, catalog, report; **không sửa mã `main`, pom hay cấu hình**. Tổng quan và cách đo: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Test | Pass | Fail | Error | Skip | Lớp test | Thời gian (cộng dồn) |
|---|---|---|---|---|---|---|
| 101 | 101 | 0 | 0 | 0 | 14 | 1.3 s |

Chạy lần 2 cho kết quả từng test giống hệt lần 1 (0/7710 test đổi trạng thái).

## 2. Số đo đánh giá

| Tiêu chí | Số đo |
|---|---|
| Code Coverage (line, tầng nghiệp vụ) | 84.6% |
| Branch Coverage (tầng nghiệp vụ) | 73.3% |
| Edge Case Coverage (chỉ báo) | 78.2% |
| Business Rule Coverage (mã BR có unit test) | không có mã BR riêng |
| Test Reliability (test pass) | 100.00% (101/101), 0 test đổi trạng thái giữa 2 lần chạy |
| **Điểm tổng hợp (Score)** | **81.8%** = không có BR: chia lại trọng số 20/20/20/10 trên 70 → 0,286×84.6 + 0,286×73.3 + 0,286×78.2 + 0,143×100.0 |

"Tầng nghiệp vụ" = package `service`, `fsm`, `job`, `listener` (module `platform`: toàn bộ package). Controller, repository, entity, DTO, mapper do IT phủ nên không tính vào số đo này nhưng vẫn hiện ở bảng dưới.

## 3. Code coverage và Branch coverage theo tầng

| Tầng | Line | Branch | Nhánh phủ | Instruction | Method |
|---|---|---|---|---|---|
| api | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| controller | 0.0% | n/a | 0/0 | 0.0% | 0.0% |
| dto | 100.0% | n/a | 0/0 | 100.0% | 100.0% |
| gateway | 91.4% | 78.2% | 122/156 | 90.9% | 89.6% |
| job | 96.2% | 100.0% | 8/8 | 97.4% | 85.7% |
| repository | 6.2% | 0.0% | 0/8 | 12.5% | 14.3% |
| service | 83.1% | 72.4% | 165/228 | 85.1% | 80.4% |
| **Cả module** | 78.8% | 73.8% | 295/400 | 80.5% | 73.1% |

### Lớp nghiệp vụ phủ thấp nhất (xếp theo số lệnh chưa phủ)

| Lớp | Tầng | Instruction phủ | Lệnh chưa phủ | Nhánh phủ |
|---|---|---|---|---|
| PaymentTransactionService | service | 0.0% | 148 | 0/14 |
| SepayWebhookService | service | 87.9% | 61 | 49/70 |
| OnlinePaymentService | service | 91.5% | 51 | 31/40 |
| StripeWebhookService | service | 92.1% | 28 | 48/63 |
| PaymentTransactionExpiryService | service | 82.1% | 15 | 8/8 |
| PaymentOutcomeApplier | service | 95.6% | 7 | 10/12 |

## 4. Business Rule coverage

Module không có mã `BR-…` riêng: luật nằm ở ADR và đặc tả tầng 3 (`docs/08`, `docs/09`), hoặc dùng chung mã BR-BH/BR-TG/BR-LT của module khác. Không đo được BR coverage theo mã; xem phần Edge case và nhánh ở trên.

## 5. Edge case coverage (chỉ báo)

JaCoCo không đo "ca biên", nên dùng hai chỉ báo: (a) nhánh còn thiếu ở tầng nghiệp vụ = ngã rẽ chưa bao giờ được chạy; (b) mật độ assert đường lỗi/âm tính. Điểm = 0,6 × branch + 0,4 × min(100, assert âm trên test ÷ 1,5 × 100).

| Chỉ báo | Giá trị |
|---|---|
| Test khai báo trong mã (`@Test`/`@ParameterizedTest`; Surefire đếm 101 lượt chạy) | 92 |
| Assert đường lỗi / âm tính (`assertThrows`, `isInstanceOf`, `never()`, `isNull/isEmpty/isFalse`…) | 118 (1.28 / test) |
| `@ParameterizedTest` | 4 |
| Từ khóa biên trong test (null, empty, expired, max, duplicate, whitespace…) | 209 |
| `InOrder` (thứ tự khóa → kiểm → ghi) | 31 |
| Nhánh tầng nghiệp vụ còn chưa chạy | 63 |

## 6. Test reliability

- Kết quả 2 lần chạy liên tiếp giống nhau, không test flaky nào xuất hiện (7710/7710 trạng thái trùng).
- `@Disabled`: 0. Test bị Skip: 0.
- `StripeWebhookServiceTest` lấy `Instant.now()` làm timestamp chữ ký (dòng 35, 199) và kiểm tra cửa sổ dung sai; nếu máy bị treo vài phút giữa lúc ký và lúc kiểm có thể đỏ giả — nên đổi sang `Clock` cố định.
- Test chậm nhất: `StripeWebhookServiceTest.doesNotApplySuccessWithWrongCurrency` 0.5 s; `StripeGatewayClientTest.clampsLongExpiryAndSupportsLegacyRequestWithoutId` 0.3 s; `PaymentGatewayWiringTest.stripeSelectsOnlyStripeAndBindsSandboxDefaults` 0.1 s.

## 7. Nhận xét và việc nên làm

- Webhook là phần được test kỹ: `SepayWebhookService` 88 %, `StripeWebhookService` 92 % (48/63 nhánh), `OnlinePaymentService` 92 %. `PaymentTransactionService` 0 % (148 lệnh).
- Module không có mã BR riêng (luật ở ADR-0159/0161/0162 và `docs/08`).
