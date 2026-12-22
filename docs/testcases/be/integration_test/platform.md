# Integration test — module platform (chung)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 9 | 65 | 65 | 0 | 0 | 23 s |

Nhóm `platform` (9 lớp, 65 test) xanh. Nhóm IT hệ thống ở gốc (`SchemaMigrationIT`, `OpenApiContractParityIT`, `DomainEventTransactionIT`, `EntityTimestampsIT`, `Tier3*`, `AiSchemaIT`) báo riêng ở tổng quan.

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler — · điểm nối liên module (`*Api` impl + listener) — · line toàn module 87.6% | **87.6%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy — · job ST — · FSM có `*FsmIT` — | **—** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper — · bảng có ca phá ràng buộc DB 0.0% | **71.4%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy — · đồng thời (vùng khóa 100.0%, endpoint ghi —) · endpoint ghi có ca tiêm lỗi / rollback — | **100.0%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 — · endpoint có ca 400/404/409 — · endpoint có `@Operation` — | **—** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 77.8% | **95.6%** |
| **Điểm tổng hợp** | | 0.20×87.6 + 0.20×0.0 + 0.20×71.4 + 0.15×100.0 + 0.15×0.0 + 0.10×95.6 | **86.7%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): —.
- Điểm nối liên module: implementation `*Api` — method public; listener —.
- Line toàn module khi chạy IT: 87.6% (803/917 dòng); branch 244/344 (70.9%).

| Tầng | Line | Branch |
|---|---|---|
| platform/audit | 89/104 (85.6%) | 49/66 (74.2%) |
| platform/cache | 241/270 (89.3%) | 98/129 (76.0%) |
| platform/config | 117/143 (81.8%) | 17/32 (53.1%) |
| platform/exception | 108/129 (83.7%) | 14/24 (58.3%) |
| platform/fsm | 8/9 (88.9%) | 3/4 (75.0%) |
| platform/metrics | 22/23 (95.7%) | 3/6 (50.0%) |
| platform/model | 20/20 (100.0%) | n/a |
| platform/security | 189/210 (90.0%) | 57/79 (72.2%) |
| platform/sequence | 9/9 (100.0%) | 3/4 (75.0%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| RedisVersionedCache | platform/cache | 93.6% | 85 | 86/106 |
| AuditRecorder | platform/audit | 81.8% | 83 | 49/66 |
| PublicPathSecurityCustomizer | platform/config | 17.8% | 83 | 0/6 |
| GlobalExceptionHandler | platform/exception | 84.2% | 54 | 12/22 |
| CacheKeys | platform/cache | 63.9% | 35 | 12/23 |
| RateLimitFilter | platform/security | 93.8% | 17 | 15/20 |

## 4. Business Workflow Coverage

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `audit_logs` | có | — | — |
| `document_counters` | có | — | — |

Tầng entity + repository + mapper: — dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: —.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Document codes (ADR-0107) → có IT đa luồng; Rate limit → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: —.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: —.
- Lớp IT đa luồng của module: `DocumentCodeIT`, `RedisRateLimiterIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: — (endpoint công khai không tính).
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): —.
- Endpoint có `@Operation` (Swagger, convention 10): —.

## 8. Test Reliability

- Pass lần đầu: 65/65 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `RateLimitIT`, `RedisRateLimiterIT`.
- Test chậm nhất: `RedisStallIT.pausedThenResumedNeverOpens` 3.3 s; `PublicCacheIT.branchEditThroughTheEntityIsVisibleOnTheNextRead` 2.5 s; `RedisStallIT.pausedRedisOpensBreakerOnlyAfterStallWindow(CapturedOutput)` 2.1 s.

## 9. Nhận xét và việc nên làm

- Platform không có endpoint / UC / FSM riêng: chỉ tính Integration Coverage (line), Data Persistence (`audit_logs`, `document_counters`), Transaction (vùng khóa `DocumentCodeIT`, rate limit) và Reliability.
- `RedisVersionedCache` (85 lệnh), `AuditRecorder` (83), `PublicPathSecurityCustomizer` (83), `GlobalExceptionHandler` (54) còn nhánh chưa chạy trong IT.
