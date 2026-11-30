# ADR-0163: UC65 xử lý & giao đơn online — khớp lại code với 08 §B sau ADR-0156

- **Trạng thái:** Proposed (BE-1 viết cho BE-2, 30/11/2026; chờ BE-2 xác nhận)
- **Liên quan:** `docs/08-tang3-be2-spec.md` §B (BR-BH-11, FSM #14), ADR-0146 (cài UC65), ADR-0156 (bỏ #10, #13), nợ D075, D091 (mới).
- **Triển khai:** `shop/fsm/OnlineOrderTransitionHandler`, `shop/service/OnlineOrderFulfillmentService.list`; test `shop/fsm/OnlineOrderTransitionHandlerTest` (mới), `OnlineOrderFulfillmentServiceTest`, `OnlineOrderFulfillmentIT`. Không migration, không đổi hợp đồng (parity giữ 248), không đụng FE.

## Bối cảnh

UC65 đã được cài ở ADR-0146. Khi đối chiếu cây nghiệp vụ UC65 với code thì thấy: FSM vẫn còn hai cạnh mà ADR-0156 đã bỏ; FSM #14 chưa có test cặp trạng thái; BR-BH-11 hứa "mọi cập nhật đều thông báo khách" nhưng chỉ có mẫu cho #6 và #8; danh sách bị lỗi 500 khi `page` cực lớn; thứ tự lỗi 409 → 400 của ADR-0146 F3 chưa được test nào khẳng định.

## Quyết định

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Hết lượt giao lại vẫn trả **400 `BR-BH-11`**, không phải 409 | Vi phạm quy tắc trả 400 kèm mã BR; 409 dành cho sai trạng thái / tranh chấp. Hợp đồng và ADR-0146 F3 đã ghi 400 |
| D2 | Đơn hết lượt giao lại **đứng ở `DELIVERY_FAILED`**, không thêm cạnh hay trạng thái nào | Giữ nguyên ADR-0156 ("tối thiểu"); ghi nợ chấp nhận D091. Các phương án khác ở bảng dưới |
| D3 | `allowedTransitions` bỏ `PAID/PROCESSING → CANCELLED` (#13) và `DELIVERY_FAILED → CANCELLED` (#10) | Phải chép đúng 08 §B. An toàn: hủy của khách kiểm `PENDING_PAYMENT` trước `validateTransition`, ST10 chỉ đi từ `PENDING_PAYMENT`; ngoài `shop` không ai dùng FSM này |
| D4 | Thêm `OnlineOrderTransitionHandlerTest` (`FsmTransitionTestBase`, đủ mọi cặp). **Không** viết `OnlineOrderFsmIT` riêng | Mọi cạnh đã chạy trên bean thật ở `OnlineOrderFulfillmentIT`, `MyOnlineOrderIT`, `OnlineOrderPaymentExpiryIT`, `OnlineOrderAutoConfirmIT`; thêm một IT nữa chỉ lặp lại |
| D5 | BR-BH-11 sửa câu chữ: chỉ #6 và #8 thông báo khách | Khớp ADR-0146 F3 và mẫu V40; thêm mẫu thì cần migration và làm đỏ test FE D065 |
| V1 | Ghim thứ tự lỗi: sai trạng thái kèm body rỗng vẫn là 409; giao lại hết lượt mà thiếu đơn vị vận chuyển thì báo "Thiếu …" trước | ADR-0146 F3 đã quy định thứ tự nhưng chưa có test |
| V2 | `listOnlineOrders` kẹp `page ≤ Integer.MAX_VALUE / size` như workforce | Trả nợ D075 cho endpoint này: 500 → 200 kèm trang rỗng |
| V3 | Lý do chỉ gồm khoảng trắng Unicode (`U+3000`) → 400 `BUSINESS_RULE_VIOLATION` (BR-BH-11) thay cho `VALIDATION_FAILED`: **chấp nhận** | Vẫn là 400, không phải 500. Không import `workforce.dto.StrippedNotBlank` vì sẽ phá ranh giới module. Có unit test ghim |
| M1, A1 | IT khóa tập key của response (24 trường của `OnlineOrder`, 8 của `OnlineOrderSummary`, không có `deliveryFailureReason`) và thêm VET / CARETAKER / ADMIN → 403 | Lấp chỗ trống trong test hiện có |

### Phương án cho D2

| Phương án | Được | Mất |
|---|---|---|
| **A0 giữ nguyên (chọn)** | Không đổi đặc tả đã duyệt, không migration | Đơn nằm mãi trong danh sách "việc cần làm"; nhân viên chỉ biết hết lượt khi bấm giao lại |
| A1 thêm cờ `canRedeliver` vào response | FE ẩn được nút giao lại | Đổi hợp đồng; FE-1 phải làm thêm |
| B cạnh `DELIVERY_FAILED → DELIVERED` "khách nhận tại quầy" | Có lối ra cho trường hợp thường gặp nhất | Đổi đặc tả T54, thêm endpoint (parity 249), FE-1 thêm nút |
| D trạng thái cuối `UNDELIVERABLE` | Danh sách sạch | Cần migration; báo cáo vẫn tính doanh thu dù có thể đã hoàn tiền tay |
| C khôi phục hủy + hoàn kho / hoàn tiền | — | Đảo ngược ADR-0156 |

## Hệ quả

- Hành vi quan sát được chỉ đổi ở hai chỗ: `listOnlineOrders` với `page` cực lớn (500 → 200), và FSM từ chối thêm hai cạnh mà vốn không endpoint nào đi.
- Kiểm thử: unit shop + payment xanh; IT shop + `OpenApiContractParityIT` + `Tier3Be2ContractWiringIT` (kết quả ghi ở `docs/time.md` / system-overview).
