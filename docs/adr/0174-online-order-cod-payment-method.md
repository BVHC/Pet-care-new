# ADR-0174: Hỗ trợ thanh toán khi nhận hàng (COD) cho đơn hàng online

- **Trạng thái:** Proposed (07/12/2026)
- **Liên quan:** `docs/08-tang3-be2-spec.md` §B (FSM #14, BR-BH-08…12), ADR-0144 (đặt đơn online), ADR-0145 (hủy / theo dõi đơn online), ADR-0146 (xử lý & giao đơn online), ADR-0156 (bỏ trả hàng), ADR-0163, ADR-0164.
- **Triển khai:** `V73__online_order_payment_method_cod.sql`, `OnlinePaymentMethod`, `OnlineOrder`, `OnlineOrderTransitionHandler`, `PlaceOnlineOrderRequest`, `OnlineOrderResponse`, `OnlineOrderSummaryResponse`, `OnlineOrderMapper`, `OnlineOrderService`, `MyOnlineOrderService`, `OnlineOrderFulfillmentService`, `m_shop.py` + OpenAPI, FE (`CheckoutPage`, `OrderConfirmationPage`, `OrderHistoryPage`, `AdminOrdersPage`, `OrderDetailPanel`, `shop.mock.ts`, `commerce.store.ts`).

## Bối cảnh

Trước đây `placeOnlineOrder` chỉ nhận `{branchId, addressId}` và mặc định thanh toán trả trước qua cổng (`ONLINE`). Cần bổ sung lựa chọn thanh toán khi nhận hàng (`COD`) nhưng giữ tương thích ngược hoàn toàn với luồng `ONLINE` (VNPay), khóa giữ hàng và không làm phình FSM bằng trạng thái mới.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Thêm enum `OnlinePaymentMethod { ONLINE, COD }`; cột `online_orders.payment_method` (`V73`, mặc định `'ONLINE'`) | Không đụng dữ liệu / test cũ; `PlaceOnlineOrderRequest.paymentMethod` optional (null → `ONLINE`) |
| D2 | Đơn `COD` khởi tạo ở `PROCESSING` (`paid_at = NULL`), `payment_due_at = now` | Vào thẳng hàng đợi "việc cần làm" của lễ tân; không bị ST10 hủy quá hạn (`PENDING_PAYMENT` only); `POST /pay` tự trả 409; không gửi mẫu `ONLINE_ORDER_PLACED` vốn yêu cầu trả tiền trước |
| D3 | Hủy đơn của khách: cho phép `(ONLINE && PENDING_PAYMENT)` hoặc `(COD && PROCESSING)` | Trước khi bàn giao vận chuyển, khách hủy đơn COD sẽ nhả `stock_reservations` và hủy `orders`; `ONLINE` ở `PAID`/`PROCESSING` vẫn trả 409 theo ADR-0156 |
| D4 | Xuất kho FEFO cho `COD` chạy lúc `ship` (`PROCESSING → SHIPPED`) qua `StockApi.consumeReservation` | Giữ tồn ở dạng `HELD` trong lúc chuẩn bị hàng để hủy còn nhả được; trừ lô thật khi hàng rời kho; `redeliver` không trừ lại |
| D5 | Ghi nhận đã thu tiền & doanh thu cho `COD` lúc `markDelivered` (`SHIPPED → DELIVERED`) | Chỉ tính doanh thu `orders.status = PAID` khi shipper đã thu tiền và giao thành công; cập nhật `paid_at = delivered_at`, ghi audit `ONLINE_ORDER_COD_PAID` và `BusinessMetrics.ORDER_PAID` |
| D6 | Cập nhật `ck_online_orders_paid_at` trong `V73` phân nhánh theo `payment_method` | Ép invariant DB: `COD` chỉ được có `paid_at` ở `DELIVERED`/`COMPLETED` và `paid_at IS NULL` ở `PROCESSING`/`SHIPPED`/`DELIVERY_FAILED`/`CANCELLED` |

## Hệ quả

- Thứ tự khóa ADR-0145 giữ nguyên ở mọi bước (`online_orders` → `orders` / `stock_reservations` → `stock_lots`).
- Doanh thu online (`SalesReportIT`) tiếp tục đọc `orders.status = PAID` và `source = ONLINE` mà không phải sửa SQL báo cáo.
- FE giữ nguyên cấu trúc màn Checkout, chỉ mở nút đặt cho `COD`, thêm huy hiệu `COD` và nút hủy ở `PROCESSING` cho đơn `COD`.

