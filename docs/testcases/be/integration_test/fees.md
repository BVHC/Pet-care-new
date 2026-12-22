# Integration test — module fees (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 1 | 10 | 10 | 0 | 0 | 3 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 100.0% · line toàn module 95.1% | **98.5%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST — · FSM có `*FsmIT` — | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper — · bảng có ca phá ràng buộc DB 0.0% | **71.4%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 100.0%, endpoint ghi 100.0%) · endpoint ghi có ca tiêm lỗi / rollback 0.0% | **70.0%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 100.0% · endpoint có ca 400/404/409 100.0% · endpoint có `@Operation` 100.0% | **100.0%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 0.0% | **80.0%** |
| **Điểm tổng hợp** | | 0.20×98.5 + 0.20×100.0 + 0.20×71.4 + 0.15×70.0 + 0.15×100.0 + 0.10×80.0 | **87.5%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 2/2 (100.0%).
- Điểm nối liên module: implementation `*Api` 3/3 (100.0%) method public; listener —.
- Line toàn module khi chạy IT: 95.1% (39/41 dòng); branch 11/12 (91.7%).

| Tầng | Line | Branch |
|---|---|---|
| api | 1/1 (100.0%) | n/a |
| controller | 5/5 (100.0%) | n/a |
| dto | 2/2 (100.0%) | n/a |
| entity | — | n/a |
| mapper | — | n/a |
| repository | — | n/a |
| service | 31/33 (93.9%) | 11/12 (91.7%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| ShippingFeeService | service | 94.0% | 11 | 11/12 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC32 | 100% |

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `shipping_fee_configs` | có | — | — |

Tầng entity + repository + mapper: — dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 1/1 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): [CFG] edit (shipping fee) → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 1/1 (100.0%).
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 0/1 (0.0%).
- Lớp IT đa luồng của module: `ShippingFeeConfigIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 2/2 (100.0%) (endpoint công khai không tính).
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 2/2 (100.0%).
- Endpoint có `@Operation` (Swagger, convention 10): 2/2 (100.0%).

## 8. Test Reliability

- Pass lần đầu: 10/10 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `ShippingFeeConfigIT`.
- Test chậm nhất: `ShippingFeeConfigIT.anIdenticalPutByTheSameAccountStillWritesTheRowAndAudits` 2.1 s; `ShippingFeeConfigIT.onlySuperManagerMayReadOrWrite` 0.2 s; `ShippingFeeConfigIT.putWaitsForTheRowLockAndAuditsTheValuesCommittedMeanwhile` 0.2 s.

## 9. Nhận xét và việc nên làm

- Module nhỏ (1 lớp IT, 10 test) nhưng phủ đủ endpoint, method ghi và có IT đa luồng sửa [CFG].
- `ShippingFeeConfigIT` có chờ thời gian thực; chưa có IT tiêm lỗi cho cập nhật phí ship.
- #3–4 (định mức vật tư) chưa xây nên không tính.
