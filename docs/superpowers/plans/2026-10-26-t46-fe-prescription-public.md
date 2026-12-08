# T46 FE — Kê đơn (mua ngoài) & trang công khai (UC48, UC15–17) Implementation Plan

> Mock-driven theo hợp đồng `docs/api`. BE kê đơn (#16–17) thuộc T38, **chưa có controller**; 11 endpoint public BE đã có. Không đoán luật: chỗ hợp đồng im lặng ghi **ASSUMPTION** (ở test case và ở đầu hàm mock).

**Spec:** `docs/api/visit-v1.md` (#16–17, schema `AddPrescriptionRequest`, `PrescriptionItem`, A5) · `docs/api/catalog-v1.md` (#19–22 public) · `docs/api/branch-v1.md` (public) · `docs/api/identity-v1.md` (`/public/vets`) · `docs/api/content-v1.md` (public) · BR-KB-03, BR-KB-06, BR-SP-01, BR-KO-01, BR-BH-02, BR-CK-01/02/03, BR-TK-20, BR-BV-01/03/04 · ADR-0005 (public ẩn danh), ADR-0071 (bài viết).

## Phạm vi

| Có | Không (và vì sao) |
|---|---|
| Kê đơn #16–17 trong bệnh án VET: chọn thuốc kê đơn, thiếu tồn → chọn *giảm SL* hoặc *mua ngoài*, xóa dòng | Hẹn tái khám: **đã xong ở T37** (`followUpDate`, BR-KB-06). T46 chỉ rà lại, không viết lại |
| Trang công khai gọi `/api/public/*`: dịch vụ, chi nhánh, bác sĩ, sản phẩm (+chi tiết), bài viết (+chi tiết) | `/public/pages/{key}` (banner, giới thiệu, FAQ) = UC21 = **T47** |
| Gỡ giỏ hàng khỏi Shop/ProductDetail (BR-CK-03: không đặt mua online) | Gỡ route `/cart`, `/checkout`… = T57 |
| HomePage, AboutPage đọc dữ liệu thật từ lớp API | Footer địa chỉ/hotline cứng, trang `/hotel`, `/help` giữ nguyên |

## Quyết định thiết kế (agent không tự đổi)

1. **Route mới:** `/services`, `/branches`, `/doctors`, `/news/:slug`. `/shop`, `/shop/:id`, `/news`, `/about`, `/` giữ path, đổi nguồn dữ liệu. Tất cả công khai (không guard).
2. **Giá (BR-CK-02):** `group` MEDICAL/GROOMING → `priceIsFrom ? "Từ X đ" : "X đ"` + ghi chú "Chi phí thực tế phụ thuộc chỉ định của bác sĩ"; `BOARDING` → "X đ / đêm". Hàm thuần `servicePriceLabel` trong `shared/utils/public-format.ts`, có unit test.
3. **Sản phẩm (BR-CK-03):** chỉ hiện *tên chi nhánh còn hàng* (ghép `inStockBranchIds` với `/public/branches`), **không** số lượng, **không** nút mua/giỏ.
4. **Bài viết:** `content` là HTML đã lọc ở BE (jsoup, ADR-0071) → render `dangerouslySetInnerHTML` ở *một* chỗ (`ArticleDetailPage`), kèm comment trỏ ADR-0071. Không thêm thư viện sanitize. Mock chỉ seed HTML an toàn.
5. **Mock mới, không nhồi vào file cũ:** `public.mock.ts` (product-categories, products, products/:id, vets), `content.mock.ts` (article-categories, articles, articles/:slug; để T47 thêm CRUD admin sau). Đăng ký trong `mock-api.ts`. `/public/branches`, `/public/services` đã có ở `branch.mock.ts`, giữ.
6. **Seed không đổi số lượng** staff/product/branch hiện có (nhiều test đếm theo seed). Bác sĩ công khai = lọc từ state identity (hiện 1 VET, chi nhánh 1 ACTIVE) — đúng hợp đồng; trang phải chịu được N bác sĩ. Bài viết: seed mới (≈8 bài, 3–4 chuyên mục) chuyển từ `pages/customer/news.mock.ts`, ảnh từ `FE/public/imgs`.
7. **Kê đơn thiếu tồn:** 400 `BR-KB-03` → UI hiện message BE nguyên văn (có số tồn) + 2 nút *Giảm xuống vừa tồn* / *Mua ngoài, giữ nguyên số lượng* + *Hủy*; bấm một nút = gửi lại cùng body kèm `shortageResolution`. Không regex số tồn. Chỉ hiện khung này khi request vừa lỗi **chưa** có `shortageResolution`.
8. **Nguồn thuốc để chọn:** `useProducts({productType:'DRUG', isActive:true})` rồi lọc client `isPrescription` (API không có filter này).
9. **Thiết kế:** không có hướng thiết kế riêng cho trang công khai → dùng token `@theme` trong `src/index.css` (cream `#fdf6ec`, nâu `#382417`, đỏ `#a43324`, Baloo 2 + Inter), `CommonPageHero`, thẻ kiểu `NewsPage`. Đủ 4 trạng thái: loading / lỗi (có thử lại) / rỗng / có dữ liệu. Responsive ≥ 360px.

## ASSUMPTION (hợp đồng im lặng — ghi vào test case)

- A1 Thứ tự lỗi #16/#17 theo mẫu #19: 400 body → 403 vai trò → 404 lượt → 403 chi nhánh → 404 GROOMING → 403 người phụ trách → 409 không `IN_PROGRESS` → 404 sản phẩm → 400 BR-KB-03.
- A2 Sản phẩm không phải thuốc kê đơn / ngừng kinh doanh → 400 `BR-KB-03`.
- A3 `REDUCE_TO_AVAILABLE` → `quantity = tồn khả dụng`, vẫn sinh dòng Order; tồn = 0 → 400 `BR-KB-03` (bảo chọn mua ngoài). `EXTERNAL_PURCHASE` → giữ `quantity`, `isExternalPurchase=true`, `externalReason=OUT_OF_STOCK_AT_PRESCRIBE`, `orderLineId=null`.
- A4 Gửi `shortageResolution` khi tồn đã đủ → xử lý như kê thường (dòng Order).
- A5 Cùng thuốc kê hai lần → hai dòng riêng (hợp đồng không cấm).
- A6 Kê đơn **không trừ kho** (kho trừ khi `PAID`, BR-BH-04); chỉ kiểm tồn khả dụng (BR-KO-01).

## Phân việc (file không chồng nhau)

| WS | Việc | File sở hữu |
|---|---|---|
| **A** | Kê đơn: types, `visit.api.ts`, hooks, mock `visit-clinical.mock.ts` + `sales.mock.ts` (`addDrugLine`/`removeDrugLine`), `PrescriptionSection`, sửa `MedicalRecordEditor`, test, sửa `mock-api.test.ts` + `DoctorWorkspacePage.test.tsx`, `.env.example` | `shared/types/visit.ts`, `shared/api/visit.api.ts`, `shared/hooks/useExam.ts`, `useVisits.ts`, mock `visit-clinical*`, `sales.mock.ts`, `components/staff/doctor/*` |
| **B1** | Lớp dữ liệu public: types, api, mock, hooks, `public-format.ts`, `queryKeys.public`, đăng ký `mock-api.ts`, test mock | `shared/types/public-site.ts`, `shared/api/{catalog,staff|identity,content}.api.ts`, `mock/public.mock.ts`, `mock/content.mock.ts`, `shared/hooks/usePublicSite.ts`, `shared/utils/public-format.ts` |
| **B2** (sau B1) | Trang mới `/services`, `/branches`, `/doctors` + route + link ở `SiteHeader`/`SiteFooter` | `pages/{services,branches,doctors}/*`, `App.tsx` (route), `SiteHeader.tsx`, `shared/constants/routes.ts` |
| **B3** (sau B1) | Nối lại `ShopPage`, `ProductDetailPage`, `NewsPage`, `ArticleDetailPage` (mới), `HomePage` (+`OurServicesStage`, `ContactVetCTA`), `AboutPage` (TEAM) | các file đó + `App.tsx` (chỉ route `/news/:slug`) |

## Kiểm chứng (bắt buộc, chạy ở `FE/`)

`npx tsc --noEmit` · `npm run lint` · `npx vitest run` (toàn bộ, trước T46 = 1077+ ca xanh) · `npm run build`. Mỗi WS tự chạy test file của mình; tôi chạy toàn bộ ở cuối. Test viết trước, thấy đỏ rồi mới code (red-green).

## Tài liệu cuối (tôi làm)

`docs/testcases/T46-fe.md` (cùng khuôn `T37-fe.md`) · `docs/time.md` hàng T46 · `docs/testcases/T37-fe.md` §B.6 (kê đơn đã xong) · `docs/architecture/system-overview.md` (1 dòng).
