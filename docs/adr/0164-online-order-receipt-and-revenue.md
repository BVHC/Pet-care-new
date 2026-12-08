# ADR-0164: UC64 nhận hàng và doanh thu của đơn online

- **Trạng thái:** Proposed (BE-1 viết cho BE-2, 30/11/2026; chờ BE-2 xác nhận)
- **Liên quan:** `docs/08-tang3-be2-spec.md` §B (BR-BH-10, 12; dòng làm rõ BR-BC-02), `docs/02-business-rules.md` BR-BC-02, ADR-0116 (Order nguồn `ONLINE`), ADR-0144 P6 (phí vận chuyển nằm ở `online_orders`), ADR-0145, ADR-0146, ADR-0156; nợ D075, D091, D092 (mới).
- **Triển khai:** `shop/service/MyOnlineOrderService.list` (kẹp `page`); test `MyOnlineOrderIT`, `SalesReportIT`. Không migration, không đổi SQL báo cáo, không đổi hợp đồng (parity giữ 248), không đụng FE.

## Bối cảnh

UC64 (theo dõi, xác nhận đã nhận #11) và ST12 (tự xác nhận #12) đã được cài ở ADR-0145 và ADR-0146. Bước cuối của cây nghiệp vụ là "doanh thu tính theo Order `PAID`, nguồn ONLINE". Báo cáo hiện cộng `orders.total_amount`, nên đơn online tự được tính, nhưng chưa test nào khẳng định điều đó. Ngoài ra Order ONLINE chỉ chứa dòng hàng, trong khi khách trả qua cổng cả tiền hàng lẫn phí vận chuyển. Kế hoạch "phí vận chuyển báo riêng" (08 §G) đã bị bỏ cùng ADR-0156.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| E1 | **Doanh thu ONLINE = tiền hàng** (`orders.total_amount`). Phí vận chuyển không vào doanh thu và chưa có báo cáo riêng (D092, chấp nhận) | Không cần migration, không đổi hợp đồng; giữ ý cũ "phí báo riêng, không gộp doanh thu"; phí được coi là khoản thu hộ trả đơn vị vận chuyển |
| E2 | `SalesReportIT` ghim hai điều: Order ONLINE `PAID` (`payment_id` NULL) vào doanh thu với nguồn `ONLINE`; Order ONLINE hủy (`ONLINE_CUSTOMER`, `ONLINE_EXPIRED`) không phải thất thu | Trước đây không test nào có ONLINE |
| E3 | `listMyOnlineOrders` kẹp `page ≤ Integer.MAX_VALUE / size`; id không phải số → 400 `MALFORMED_REQUEST` (IT) | Trả D075 cho endpoint này: 500 → 200 kèm trang rỗng |
| E4 | Sửa comment cũ trong `MyOnlineOrderService.cancel` (cạnh #13 đã gỡ ở ADR-0163) | Chỉ sửa chữ, không đổi hành vi |
| E5 | Doanh thu ghi lúc `PAID`, không chờ `COMPLETED`; đơn kẹt ở `DELIVERY_FAILED` (D091) vẫn được tính | Đúng BR-BC-02. FE thiếu nhãn `ONLINE` trong `SOURCE_LABELS`: đã ghi vào "Nợ FE" ở `frontend-notes.md` |

### Phương án cho E1

| Phương án | Được | Mất |
|---|---|---|
| **A tiền hàng (chọn)** | Không migration, không đổi hợp đồng | Doanh thu ONLINE ≠ tiền về cổng; không báo cáo nào thấy tổng phí |
| B phí thành dòng Order `SHIPPING` | Doanh thu = đúng số tiền khách trả | Migration `order_lines.line_type`; dòng không có sản phẩm / kho; sửa `sales`, `findLines`, FE, IT của shop / payment |
| C cột `shippingFee` riêng trong báo cáo doanh thu | Thấy được phí, doanh thu vẫn sạch | Đổi hợp đồng `report-v1` (FE-1); thêm interface chéo module hoặc SQL chạm bảng của `shop` |

## Hệ quả

- Hành vi quan sát được chỉ đổi ở `GET /me/online-orders` với `page` cực lớn (500 → 200).
- Muốn đối chiếu doanh thu với tiền về cổng thì phải cộng thêm `online_orders.shipping_fee` của các đơn đã `PAID` (D092).
