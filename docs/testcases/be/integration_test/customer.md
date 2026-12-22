# Integration test — module customer (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 10 | 180 | 180 | 0 | 0 | 23 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 92.0% · điểm nối liên module (`*Api` impl + listener) 100.0% · line toàn module 80.3% | **90.9%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 88.9% · job ST — · FSM có `*FsmIT` — | **88.9%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 83.5% · bảng có ca phá ràng buộc DB 33.3% | **81.7%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 95.7% · đồng thời (vùng khóa 100.0%, endpoint ghi 56.2%) · endpoint ghi có ca tiêm lỗi / rollback 25.0% | **69.2%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 80.0% · endpoint có ca 400/404/409 92.0% · endpoint có `@Operation` 92.0% | **86.0%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 80.0% | **96.0%** |
| **Điểm tổng hợp** | | 0.20×90.9 + 0.20×88.9 + 0.20×81.7 + 0.15×69.2 + 0.15×86.0 + 0.10×96.0 | **85.2%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 23/25 (92.0%).
  - Chưa IT nào chạy tới: `GET /api/customers/{}/merge-preview`, `POST /api/customer-merges`.
- Điểm nối liên module: implementation `*Api` 18/18 (100.0%) method public; listener —.
- Line toàn module khi chạy IT: 80.3% (797/992 dòng); branch 256/397 (64.5%).

| Tầng | Line | Branch |
|---|---|---|
| api | 13/14 (92.9%) | n/a |
| controller | 43/45 (95.6%) | n/a |
| dto | 34/45 (75.6%) | 8/20 (40.0%) |
| entity | 113/131 (86.3%) | 19/32 (59.4%) |
| mapper | — | n/a |
| repository | 34/45 (75.6%) | 9/12 (75.0%) |
| service | 560/712 (78.7%) | 220/333 (66.1%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| CustomerMergeService | service | 4.3% | 748 | 0/80 |
| CustomerApiService | service | 92.1% | 21 | 26/34 |
| PetWeightApiService | service | 87.1% | 18 | 17/25 |
| PetService | service | 96.0% | 15 | 27/32 |
| CustomerQueryService | service | 93.0% | 10 | 9/12 |
| CustomerSearchService | service | 96.5% | 7 | 8/10 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| ST19 | 100% |
| UC06 | 100% |
| UC22 | 100% |
| UC23 | 100% |
| UC24 | 100% |
| UC25 | 100% |
| UC26 | 100% |
| UC27 | 0% |
| UC44 | 100% |

UC27 (gộp hồ sơ khách, `custmerge-v1`: `GET /customers/{id}/merge-preview`, `POST /customer-merges`) đã có mã (`CustomerMergeService`, commit `d964e916`) nhưng chưa có IT.

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `addresses` | có | có | — |
| `customer_merges` | có | — | — |
| `customers` | có | — | — |
| `pet_allergies` | có | — | có |
| `pets` | có | — | có |
| `weight_records` | có | — | — |

Tầng entity + repository + mapper: 147/176 (83.5%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 22/23 (95.7%).
  - Chưa chạy: `CustomerMergeService.merge`.
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Customer → có IT đa luồng.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 9/16 (56.2%).
  - Chưa có: `POST /api/customer-merges`, `PATCH /api/me/customer-profile`, `POST /api/me/addresses`, `PATCH /api/me/addresses/{}`, `DELETE /api/me/addresses/{}`, `POST /api/me/addresses/{}/set-default`, `PUT /api/pets/{}/allergies`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 4/16 (25.0%).
- Lớp IT đa luồng của module: `CustomerModuleApiIT`, `PetIT`, `PetLifecycleIT`.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 20/25 (80.0%) (endpoint công khai không tính).
  - Chưa có: `GET /api/customers/{}/merge-preview`, `POST /api/customer-merges`, `POST /api/me/addresses/{}/set-default`, `GET /api/pets/{}/weights`, `POST /api/pets/{}/weights`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 23/25 (92.0%).
  - Chưa có: `GET /api/customers/{}/merge-preview`, `POST /api/customer-merges`.
- Endpoint có `@Operation` (Swagger, convention 10): 23/25 (92.0%).
  - Thiếu: `GET /api/customers/{}/merge-preview`, `POST /api/customer-merges`.

## 8. Test Reliability

- Pass lần đầu: 180/180 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): `CustomerModuleApiIT`, `PetLifecycleIT`.
- Test chậm nhất: `CustomerSearchIndexIT.searchByNameUsesTheUnaccentedTrigramIndex` 1.6 s; `CustomerSearchIndexIT.searchByPetNameUsesTheUnaccentedTrigramIndex` 1.3 s; `AddressBookIT.queriesUseCustomerIndex` 1.0 s.

## 9. Nhận xét và việc nên làm

- **Gộp khách chưa có IT**: `CustomerMergeService.merge` (748 lệnh) phát `CustomerMergedEvent`, và cả 7 listener `*CustomerMergedListener` (appointment, boarding, care, content, sales, shop, visit) đều chưa từng chạy. Cần một IT chuỗi kiểm mọi hệ quả trong một transaction và rollback khi một listener lỗi.
- Chưa có ca 401/403 cho `GET` / `POST /api/pets/{id}/weights` và `POST /api/me/addresses/{id}/set-default`.
- 7/16 endpoint ghi chưa có IT đa luồng (hồ sơ, địa chỉ, dị ứng).
