# Integration test — module catalog (BE-2)

> Chạy ngày 22/12/2026 trên nhánh `manh` @ `5cdb6a2d` (working tree có test unit chưa commit, không ảnh hưởng IT), `mvn verify` (Failsafe) theo từng nhóm module, Testcontainers `pgvector/pgvector:pg17`, JaCoCo 0.8.13 gắn qua `JAVA_TOOL_OPTIONS`. **Không sửa mã `main`, test, pom hay cấu hình.** Tổng quan, cách đo và công thức: [`00-tong-quan.md`](./00-tong-quan.md).

## 1. Kết quả chạy

| Lớp IT của module | Test | Pass | Fail / Error | Skip | Thời gian (cộng dồn) |
|---|---|---|---|---|---|
| 3 | 34 | 34 | 0 | 0 | 7 s |

## 2. Điểm theo tiêu chí

| Tiêu chí | Trọng số | Thành phần đo | Điểm |
|---|---|---|---|
| Integration Coverage | 20 % | endpoint chạy tới handler 100.0% · điểm nối liên module (`*Api` impl + listener) 100.0% · line toàn module 93.7% | **98.1%** |
| Business Workflow Coverage | 20 % | UC có endpoint chạy 100.0% · job ST — · FSM có `*FsmIT` — | **100.0%** |
| Data Persistence & Integrity | 20 % | bảng được IT đọc/ghi/kiểm trực tiếp 100.0% · tầng entity/repository/mapper 100.0% · bảng có ca phá ràng buộc DB 16.7% | **83.3%** |
| Transaction & Consistency | 15 % | method ghi `@Transactional` được chạy 100.0% · đồng thời (vùng khóa 0.0%, endpoint ghi 0.0%) · endpoint ghi có ca tiêm lỗi / rollback 100.0% | **70.0%** |
| Integration Contract & Security | 15 % | endpoint cần đăng nhập có ca 401/403 77.8% · endpoint có ca 400/404/409 90.9% · endpoint có `@Operation` 18.2% | **69.8%** |
| Test Reliability | 10 % | test pass lần đầu 100.0% · lớp IT không chờ thời gian thực 100.0% | **100.0%** |
| **Điểm tổng hợp** | | 0.20×98.1 + 0.20×100.0 + 0.20×83.3 + 0.15×70.0 + 0.15×69.8 + 0.10×100.0 | **87.3%** |

Thành phần không áp dụng cho module ("—") bị bỏ và trọng số chia lại cho các thành phần còn lại của cùng tiêu chí.

## 3. Integration Coverage

- Endpoint (handler controller được JaCoCo ghi nhận đã chạy trong IT): 22/22 (100.0%).
- Điểm nối liên module: implementation `*Api` 17/17 (100.0%) method public; listener —.
- Line toàn module khi chạy IT: 93.7% (566/604 dòng); branch 223/282 (79.1%).

| Tầng | Line | Branch |
|---|---|---|
| api | 3/3 (100.0%) | n/a |
| controller | 39/39 (100.0%) | n/a |
| dto | 18/18 (100.0%) | n/a |
| entity | 53/53 (100.0%) | n/a |
| exception | 2/2 (100.0%) | n/a |
| mapper | — | n/a |
| repository | — | n/a |
| service | 451/489 (92.2%) | 223/282 (79.1%) |

Lớp nghiệp vụ còn nhiều lệnh chưa chạy trong IT:

| Lớp | Tầng | Instruction phủ | Lệnh chưa chạy | Nhánh phủ |
|---|---|---|---|---|
| ServiceCatalogService | service | 85.3% | 78 | 63/80 |
| ProductService | service | 88.3% | 63 | 58/70 |
| VaccineTypeService | service | 79.4% | 44 | 12/18 |
| VaccinationProtocolService | service | 86.9% | 36 | 22/28 |
| ProductCategoryService | service | 80.6% | 24 | 5/10 |
| PublicCatalogService | service | 98.3% | 11 | 43/48 |

## 4. Business Workflow Coverage

| UC / ST | Endpoint của UC được IT chạy |
|---|---|
| UC15 | 100% |
| UC16 | 100% |
| UC28 | 100% |
| UC29 | 100% |
| UC30 | 100% |
| UC31 | 100% |
| UC49 | 100% |
| UC66 | 100% |

## 5. Data Persistence & Integrity

| Bảng | IT truy vấn SQL trực tiếp | IT dùng repository | Ca phá ràng buộc DB |
|---|---|---|---|
| `kennel_types` | có | — | — |
| `product_categories` | có | có | — |
| `products` | có | — | có |
| `services` | có | — | — |
| `vaccination_protocols` | có | — | — |
| `vaccine_types` | có | — | — |

Tầng entity + repository + mapper: 53/53 (100.0%) dòng chạy trong IT.

## 6. Transaction & Consistency

- Method public ghi (`@Transactional` không `readOnly`) của service được IT chạy: 12/12 (100.0%).
- Vùng khóa (`docs/architecture/concurrency-locking.md`): Branch / catalog edits (catalog) → **chưa có IT đa luồng**.
- Endpoint ghi được một IT đa luồng / `*LockIT` gọi tới: 0/11 (0.0%).
  - Chưa có: `POST /api/product-categories`, `PATCH /api/product-categories/{}`, `POST /api/products`, `PATCH /api/products/{}`, `POST /api/services`, `PATCH /api/services/{}`, `POST /api/vaccine-types`, `PATCH /api/vaccine-types/{}`, `DELETE /api/vaccine-types/{}`, `POST /api/vaccination-protocols`, `PATCH /api/vaccination-protocols/{}`.
- Endpoint ghi có IT tiêm lỗi (`@MockitoSpyBean` / `doThrow` / `doAnswer`) để kiểm rollback: 11/11 (100.0%).
- Lớp IT đa luồng của module: không có.

## 7. Integration Contract & Security

- Endpoint cần đăng nhập có ca 401/403: 14/18 (77.8%) (endpoint công khai không tính).
  - Chưa có: `PATCH /api/product-categories/{}`, `GET /api/services/{}`, `PATCH /api/services/{}`, `PATCH /api/vaccination-protocols/{}`.
- Endpoint có ca lỗi 400/404/409 (kiểm envelope lỗi): 20/22 (90.9%).
  - Chưa có: `GET /api/public/services`, `GET /api/public/product-categories`.
- Endpoint có `@Operation` (Swagger, convention 10): 4/22 (18.2%).
  - Thiếu: `GET /api/product-categories`, `POST /api/product-categories`, `PATCH /api/product-categories/{}`, `GET /api/products`, `POST /api/products`, `GET /api/products/{}`, `PATCH /api/products/{}`, `GET /api/services`, `POST /api/services`, `GET /api/services/{}`, `PATCH /api/services/{}`, `GET /api/vaccine-types`, `POST /api/vaccine-types`, `PATCH /api/vaccine-types/{}`, `DELETE /api/vaccine-types/{}`, `GET /api/vaccination-protocols`, `POST /api/vaccination-protocols`, `PATCH /api/vaccination-protocols/{}`.

## 8. Test Reliability

- Pass lần đầu: 34/34 (100.0%); flaky (đỏ rồi xanh khi chạy lại): 0.
- Lớp IT có chờ thời gian thực (`Thread.sleep`, `atMost`, Awaitility): không có.
- Test chậm nhất: `CatalogAdminIT.productRulesAreEnforced` 1.2 s; `CatalogAdminIT.protocolRulesAndQueryApi` 0.6 s; `CatalogAdminIT.serviceRulesAndKennelType` 0.4 s.

## 9. Nhận xét và việc nên làm

- Không có IT đa luồng nào cho sửa danh mục (ADR-0106: `findByIdForUpdate` trước read-modify-write): thêm một IT hai luồng cùng PATCH một sản phẩm / dịch vụ.
- Swagger: 4/22 endpoint có `@Operation` (D026).
- 4 endpoint chưa có ca 401/403: `PATCH /product-categories/{id}`, `GET` + `PATCH /services/{id}`, `PATCH /vaccination-protocols/{id}`.
- Điểm mạnh: 100 % endpoint và method ghi được chạy; mọi endpoint ghi nằm trong IT có tiêm lỗi.
