# Thiết kế: thanh toán khi nhận hàng (COD) và hoàn thiện thanh toán online

- **Ngày:** 28/11/2026 · **Trạng thái:** chờ Hiến duyệt · **Hướng đã chọn:** A + B (Hiến, 28/11/2026)
- **Người đọc:** người cài BE-2 (shop, payment, sales, inventory) và FE-1 (cửa hàng, màn lễ tân).
- **Liên quan:** `docs/08-tang3-be2-spec.md` §B, §C; ADR-0137, 0144, 0145, 0146, 0156; `docs/api/shop-v1.md`, `payment-v1.md`; `docs/payment-gateway-setup.md`; `time.md` T64, T65, T67, T68, T76.
- Sau khi duyệt: viết ADR cho phần B (số kế tiếp còn trống, dự kiến 0159) rồi lập kế hoạch cài.

## 1. Ý định và lý do

Đơn online hiện chỉ trả trước qua cổng (giả định A4, 08 §B). Bốn quyết định riêng lẻ hợp lý, ghép lại thì thiếu lối thoát:

- A4: chỉ trả trước.
- ADR-0156: đơn đã `PAID` không hủy được, không hoàn tiền.
- `DELIVERY_FAILED` hết lượt giao lại thì đứng yên.
- Giao dịch thành công về muộn cho đơn đã hủy chỉ hiện ở đối soát.

Hệ quả: khách phải trả tiền trước, nhưng hệ thống không có đường trả tiền lại hay đóng đơn giao hỏng.

COD còn phổ biến ở Việt Nam. Với COD, tiền chưa đi trước, nên hủy đơn và đóng đơn giao hỏng không cần hoàn tiền. Vì vậy COD khớp với việc đã bỏ hoàn tiền.

Ngoài ra, ở `dev` ngày 28/11 BE chưa có `pay`, callback, ST11, và `OnlineOrderApi` vẫn là placeholder ném lỗi. Do đó chưa đơn thật nào tới được `PAID`. Phần A bắt buộc vì đề cương có UC63, S02, ST11, ST14.

## 2. Mục tiêu, không làm, phản mục tiêu

**Mục tiêu**
- **A:** đơn trả trước đi trọn `PENDING_PAYMENT → PAID` qua cổng. Demo cục bộ dùng `FAKE`, sandbox VNPay khi có tunnel cố định.
- **B:** khách chọn COD khi đặt. Đơn COD đi trọn đặt → xác nhận → xử lý → giao → nhận. Khách hủy được trước khi chi nhánh xác nhận. Lễ tân đóng được đơn COD giao hỏng.

**Không làm**
- Hoàn tiền qua cổng, trả hàng (giữ ADR-0156; đơn trả trước vẫn như hiện tại).
- Đối soát tiền thu hộ với đơn vị vận chuyển, phí COD, giới hạn giá trị đơn COD, tích hợp API hãng vận chuyển.
- Công tắc [CFG] bật/tắt COD.
- Khách tự hủy đơn COD sau khi chi nhánh đã xác nhận.
- Job tự hủy đơn COD chưa xác nhận.

**Phản mục tiêu** (có chạy cũng coi là hỏng)
- Đơn COD làm sai tồn thực hoặc doanh thu: trừ kho hai lần, hoặc ghi doanh thu trước khi thu tiền.
- Luồng trả trước, ST10, ST12 đổi hành vi.
- Tiền COD đi vào ca thu ngân.

## 3. Ràng buộc

- Module shop, payment, sales, inventory thuộc BE-2 (Dũng). Đổi đặc tả phải qua ADR.
- **Migration:** repo hiện tới V67, thiếu V65. Theo ghi chú phiên trước (chưa kiểm lại), V68 dành cho trigger bệnh án, nên dự kiến dùng V69. Trước khi đặt số, kiểm `flyway_schema_history` ở cả 5433 và 5434, và kiểm repo.
- Giữ thứ tự khóa của ADR-0144 P1 và ADR-0145 C3.
- Hợp đồng sửa qua `docs/api/generator/m_shop.py` (sinh `shop-v1`). Chạy `check-contracts.mjs`, cập nhật pin của `OpenApiContractParityIT`.
- FE không dùng emoji (icon `lucide-react`), chỉ làm khổ 1280 px.
- Hạn M5: 11/12/2026.

## 4. Các hướng đã xét

| Hướng | Được | Mất |
|---|---|---|
| Chỉ A | Ít việc nhất, đúng đặc tả đã duyệt | Lỗ hổng trả trước mà không trả lại được vẫn còn |
| **A + B (chọn)** | Khớp thực tế; nhánh COD có lối thoát mà không đảo ADR-0156 | Thêm 1 migration, 1 trạng thái, 1 endpoint, sửa FE hai phía |
| A + C (đặt online, nhận và trả ở quầy) | Dùng lại luồng thu tiền của quầy | Phải nới ADR-0144 P4; không phải COD đúng nghĩa |

**Sửa so với lúc gợi ý:** `FakeGatewayClient` là mặc định (`PAYMENT_GATEWAY=FAKE`) và FE có trang `/payment/mock-gateway`. Vậy phần A demo được trên máy mà không cần tunnel. Lợi ích "demo không cần cổng" của B nhỏ hơn đã nói; lý do chính của B là khớp thực tế và có lối thoát.

## 5. Phần A: hoàn thiện thanh toán online

Làm theo 08 §C, không đổi đặc tả. Còn thiếu:

- payment-v1 #1 `POST /me/online-orders/{id}/pay`, #2 `GET /me/payment-transactions/{id}`, #3 callback, và job ST11.
- `OnlineOrderApi` bản thật (`markPaid`, `markPaymentCancelled`); xóa `OnlineOrderApiPlaceholder` (hai bean cùng interface làm hỏng việc tiêm). Thêm `OnlineOrder.markPaid(now)`.
- `markPaid` làm trong một transaction: `PENDING_PAYMENT → PAID`, `StockApi.consumeReservation`, `OnlineSalesOrderApi.markPaid`, thông báo `ONLINE_ORDER_PAID` (+ `_APP`). Gọi lại không đổi gì. Phần B gọi đúng hai API này, nhưng ở hai bước khác nhau (mục 6.3).

Ba chỗ lệch phải xử lý khi nối, ghi vào ADR của T65:

1. Trang cổng giả lập của FE (`PaymentGatewayMockPage`) ký callback bằng khóa mock của FE (`MOCK_GATEWAY_SECRET`), body dạng chung. Còn `FakeGatewayClient` của BE ký các tham số `vnp_*` theo VNPay. Khi chạy BE thật, chọn một trong hai: trang giả lập gửi lại nguyên các tham số `vnp_*` mà BE gắn vào `redirectUrl`, hoặc BE nhận dạng chung.
2. `PAYMENT_RETURN_URL` mặc định là `/checkout/result`, trong khi FE nhận ở `/payment?transactionId=`. Phải đồng bộ.
3. VNPay có thể gọi IPN bằng `GET` (`payment-gateway-setup.md` §5).

FE: khi `pay` thật, gỡ luật `pay` khỏi `VITE_API_MOCK_ONLY` là `GATEWAY_CLOSED` tự hết (`mock-scope.ts`). Tiêu chí "thanh toán sandbox thật" của T65 và T76 chỉ đạt khi có tunnel; demo dùng `FAKE`, không báo đạt.

## 6. Phần B: COD

### 6.1 Mô hình

- Cột mới `online_orders.payment_method VARCHAR(20) NOT NULL DEFAULT 'GATEWAY'`, `CHECK IN ('GATEWAY', 'COD')`. Đơn cũ thành `GATEWAY`.
- Trạng thái mới `PENDING_CONFIRMATION` ("Chờ xác nhận"), loại INIT, chỉ cho đơn COD.
- `payment_due_at` cho phép NULL, kèm `CHECK ((payment_method = 'GATEWAY') = (payment_due_at IS NOT NULL))`.

### 6.2 FSM #14 bổ sung

Đơn `GATEWAY` không đổi gì.

| # | Từ → Sang | Sự kiện | Người làm | Điều kiện | Hệ quả |
|---|---|---|---|---|---|
| 14 | — → `PENDING_CONFIRMATION` | Đặt hàng COD | A02 | Như #1 | Giữ hàng; Order `ONLINE` `PENDING`; ST09 chốt phí; dọn giỏ; thông báo `ONLINE_ORDER_PLACED_COD` |
| 15 | `PENDING_CONFIRMATION` → `PROCESSING` | Xác nhận đơn (đã gọi khách) | A06 của chi nhánh xử lý | — | Dùng endpoint `start-processing` |
| 16 | `PENDING_CONFIRMATION` → `CANCELLED` | Khách hủy | A02 | — | Nhả giữ hàng; Order `CANCELLED` (`ONLINE_CUSTOMER`) |
| 17 | `PENDING_CONFIRMATION` → `CANCELLED` | Lễ tân hủy (không liên lạc được khách) | A06 | Lý do bắt buộc | Nhả giữ hàng; Order `CANCELLED` (`ONLINE_STAFF`); thông báo `ONLINE_ORDER_CANCELLED` |
| 6 (COD) | `PROCESSING` → `SHIPPED` | Bàn giao vận chuyển | A06 | Như #6 | Như #6, thêm: trừ kho FEFO từ phần giữ (`consumeReservation`), cùng một transaction |
| 7 (COD) | `SHIPPED` → `DELIVERED` | Đã giao, đã thu tiền | A06 | — | Order `PAID` + `paid_at = delivered_at = bây giờ`, cùng một transaction |
| 18 | `DELIVERY_FAILED` → `CANCELLED` | Đóng đơn COD giao hỏng (khách từ chối nhận, hết lượt giao lại…) | A06 | Chỉ đơn COD; lý do bắt buộc | Hoàn hàng về đúng các lô đã xuất ở #6 (movement `SALE_REVERT`); Order `CANCELLED` (`ONLINE_STAFF`); thông báo `ONLINE_ORDER_CANCELLED` |

- Đơn `GATEWAY` gọi #18 vẫn trả 409 (giữ ADR-0156).
- `OnlineOrderTransitionHandler`: thêm `PENDING_CONFIRMATION → {PROCESSING, CANCELLED}` và đưa `PENDING_CONFIRMATION` vào `initialStates`. Cạnh `DELIVERY_FAILED → CANCELLED` đã có sẵn (sót lại từ #10). Service kiểm `payment_method` trước `validateTransition`, như cách hiện kiểm đúng cạnh vào `SHIPPED`.

### 6.3 Kho: trừ lúc bàn giao (chờ Hiến chọn)

Đây là câu hỏi duy nhất cần Hiến quyết. Có hai lựa chọn.

**Lựa chọn 1, đề xuất: trừ kho lúc bàn giao (#6), hoàn về đúng lô nếu đơn hỏng (#18).**
- Hàng được giữ (`HELD`) từ lúc đặt tới lúc bàn giao. Tồn khả dụng đã trừ phần giữ, nên quầy không bán được.
- Bàn giao: `consumeReservation` trừ FEFO theo ngày bàn giao. Nếu thiếu lô hợp lệ (lô hết hạn, hoặc tồn bị điều chỉnh giảm dưới phần giữ theo ADR-0144 P3), trả 400 `BR-BH-09` nêu sản phẩm thiếu, thay vì 500 từ `IllegalStateException`. Lễ tân thấy lỗi trước khi hàng rời quầy.
- Giao lại (#9) không đụng kho: hàng nằm ở đơn vị vận chuyển.
- Đóng đơn hỏng (#18): hàm mới `StockApi.revertSale(orderRef, actorId)` cộng lại đúng các lô đã có movement `SALE` âm của Order đó, với movement mới `SALE_REVERT`, nguồn `orders`. Gọi lại không đổi gì. Lô đã hết hạn lúc hoàn vẫn được cộng; quản lý xử lý bằng điều chỉnh tồn.
- Theo khuôn sẵn có: `VACCINATION_REVERT`, `RECEIPT_CANCEL`, và `TRANSFER_CANCEL` của T74 ("hoàn đúng lô nguồn", BR-KO-10).
- Kiểm kê (BR-KO-12, T74) đúng mà không cần xử lý riêng: hàng đã rời kệ thì cũng đã rời tồn hệ thống. Truy vết lô (UC79) thấy `SALE` lúc bàn giao và `SALE_REVERT` lúc hoàn.
- Cái giá: thêm lại một phần nhỏ của logic hoàn hàng mà ADR-0156 đã bỏ (`restock`, chưa từng cài), chỉ cho COD giao hỏng. Không mở lại hoàn tiền.

**Lựa chọn 2: trừ kho lúc giao thành công (#7).**
- Giao hỏng chỉ cần `StockApi.release`, không cần `SALE_REVERT`.
- Nhưng hàng đang đi giao vẫn nằm trong tồn hệ thống. Kiểm kê (BR-KO-12) so số đếm từng lô với tồn hệ thống, nên sẽ báo thiếu, tự tạo điều chỉnh `COUNT_DIFF` âm, rồi bước giao bị lỗi thiếu hàng. Lỗi này xảy ra mỗi lần kiểm kê lúc có đơn COD đang giao, không phải hiếm.
- Muốn sửa thì kiểm kê phải biết lượng đang đi giao theo từng lô, mà `HELD` chỉ ghi theo sản phẩm. Phải thêm giữ hàng theo lô, hoặc chặn xác nhận kiểm kê khi có đơn COD đang giao.
- Còn phải tính FEFO theo ngày bàn giao, để lô hết hạn khi hàng đang đi đường không làm hỏng bước giao.

T74 chưa cài (`time.md`: NOT_STARTED, hạn 03–04/12), nên lỗi của lựa chọn 2 chưa xảy ra, nhưng sẽ xảy ra khi T74 xong. Chuyển kho (BR-KO-08) giới hạn theo tồn khả dụng nên không bị ảnh hưởng ở cả hai lựa chọn.

Phần còn lại của tài liệu viết theo lựa chọn 1.

### 6.4 Tiền

- Order `ONLINE` của đơn COD ở `PENDING` tới lúc giao, kể cả sau khi kho đã trừ ở bước bàn giao. Giao thành công thì chuyển `PAID` qua `OnlineSalesOrderApi.markPaid`, `payment_id` NULL như đơn trả trước (`ck_orders_paid_payment` đã cho phép). Đóng đơn hỏng (#18) thì Order vẫn `PENDING` nên `OnlineSalesOrderApi.cancel` dùng được (thêm loại hủy `STAFF` ánh xạ sang `ONLINE_STAFF`).
- Doanh thu ghi theo lúc `PAID`, tức lúc giao. Báo cáo nhóm `ONLINE` không đổi cách tính.
- Lễ tân bấm "Đã giao" nghĩa là đã có xác nhận thu đủ từ đơn vị vận chuyển. Không ghi vào ca thu ngân, không đối soát tiền thu hộ.
- `pay` (payment-v1 #1) với đơn COD trả 409 `INVALID_STATE_TRANSITION` (đơn không ở `PENDING_PAYMENT`).
- ST10 không đụng đơn COD vì chỉ lọc `PENDING_PAYMENT`. ST12 tự xác nhận đơn COD `DELIVERED` như đơn trả trước.

### 6.5 Schema (một migration)

- Thêm `payment_method`; bỏ `NOT NULL` của `payment_due_at`; thêm CHECK `payment_due_at` theo phương thức (6.1).
- `ck_online_orders_status` thêm `PENDING_CONFIRMATION`. Thêm CHECK chốt cặp trạng thái và phương thức: `PENDING_PAYMENT` chỉ đi với `GATEWAY`, `PENDING_CONFIRMATION` chỉ đi với `COD`.
- Viết lại `ck_online_orders_paid_at`:
  - `GATEWAY`: giữ như cũ.
  - `COD`: `paid_at` có giá trị khi và chỉ khi trạng thái là `DELIVERED` hoặc `COMPLETED`. Mọi trạng thái khác, kể cả `CANCELLED`, có `paid_at` NULL.
- `ck_online_orders_shipped_at`: đưa `PENDING_CONFIRMATION` vào nhóm có `shipped_at IS NULL`.
- `orders.ck_orders_cancel_type` thêm `ONLINE_STAFF`.
- `stock_movements.ck_stock_movements_movement_type` thêm `SALE_REVERT` (lựa chọn 1 ở 6.3).
- Thêm hai mẫu thông báo `ONLINE_ORDER_PLACED_COD` (EMAIL) và `ONLINE_ORDER_PLACED_COD_APP` (IN_APP). Biến: `ma_don`, `tong_tien`, `ten_khach` (chỉ email). Nội dung: đơn đã đặt, tổng tiền, thanh toán khi nhận hàng, chi nhánh sẽ gọi xác nhận trước khi giao.
- Không cần index mới: danh sách việc cần làm dùng `ix_online_orders_branch_status_due`.

### 6.6 API (`shop-v1`)

- `PlaceOnlineOrderRequest.paymentMethod` (`GATEWAY` | `COD`), không bắt buộc, vắng thì coi là `GATEWAY`. FE cũ và test cũ vẫn chạy.
- `OnlineOrder` và `OnlineOrderSummary` thêm `paymentMethod`; `paymentDueAt` thành nullable.
- `OnlineOrderStatus` thêm `PENDING_CONFIRMATION`.
- `start-processing` nhận `PAID` (GATEWAY) hoặc `PENDING_CONFIRMATION` (COD).
- `ship`: với đơn COD, trừ kho FEFO (6.3); thiếu hàng trả 400 `BR-BH-09`.
- `mark-delivered`: với đơn COD, Order `PAID` và `paid_at` (6.4).
- `cancelMyOnlineOrder` nhận `PENDING_PAYMENT` hoặc `PENDING_CONFIRMATION`.
- **Mới:** `POST /online-orders/{onlineOrderId}/cancel`, dành cho A06 của chi nhánh xử lý, body `ReasonRequest`. Chỉ nhận đơn COD ở `PENDING_CONFIRMATION` hoặc `DELIVERY_FAILED`; đơn `GATEWAY` trả 409. Thứ tự lỗi theo khuôn F3 của ADR-0146.
- `listOnlineOrders` mặc định đưa thêm `PENDING_CONFIRMATION` vào nhóm việc cần làm.
- Hợp đồng FE↔BE và pin `OpenApiContractParityIT` tăng một operation; người cài đếm lại và cập nhật.

### 6.7 Thông báo

| Sự kiện | Mẫu |
|---|---|
| Đặt COD (#14) | `ONLINE_ORDER_PLACED_COD` (+ `_APP`) |
| Lễ tân hủy (#17, #18) | `ONLINE_ORDER_CANCELLED` (+ `_APP`), biến `ly_do` |
| Khách hủy (#16) | Như #3 hiện tại |
| Giao COD thành công | Không gửi (như #7) |

Chọn kênh theo BR-TB-02, như `OnlineOrderNotices`. Mock FE tăng 2 mẫu.

### 6.8 FE

**Khách: trang đặt hàng.** Thêm khối "Phương thức thanh toán", mặc định online:

```
Phương thức thanh toán
( ) Thanh toán online qua VNPay        Trả ngay, đơn được giữ hàng 24 giờ
(•) Thanh toán khi nhận hàng (COD)     Trả tiền mặt cho nhân viên giao hàng

[ Đặt hàng ]    ← COD;  online: [ Đặt hàng và thanh toán ]
```

- COD đặt xong thì chuyển sang chi tiết đơn kèm toast, không gọi `pay`.
- Bỏ câu ghi cứng ở `CheckoutPage.tsx:115`, thay bằng câu theo phương thức đã chọn.

**Khách: chi tiết đơn và lịch sử đơn.**
- Hiện phương thức thanh toán.
- Ghi chú cho `PENDING_CONFIRMATION`: chi nhánh sẽ gọi xác nhận. Đơn COD `SHIPPED`: chuẩn bị {tổng tiền} để trả khi nhận.
- Nút Hủy ở `PENDING_CONFIRMATION`. Nút Thanh toán chỉ hiện ở đơn `GATEWAY` + `PENDING_PAYMENT`. Dòng hạn thanh toán chỉ hiện khi có `paymentDueAt`.
- Badge, tones, timeline có nhãn "Chờ xác nhận".
- `OrderTimeline` hiện giả định "đã thanh toán" đứng trước "đã bàn giao". Đơn COD có `paidAt` sau khi giao, nên thứ tự các bước phải theo phương thức thanh toán.

**Lễ tân** (`AdminOrdersPage`, T68):
- Đơn COD `PENDING_CONFIRMATION`: nút "Xác nhận đơn" (gọi `start-processing`) và "Hủy đơn" (bắt buộc lý do).
- Đơn COD `SHIPPED`: nút "Đã giao, đã thu {tổng tiền}".
- Đơn COD `DELIVERY_FAILED`: thêm "Hủy đơn" cạnh "Giao lại".
- Danh sách có nhãn "COD".

**Mock:** `shop.mock`, `commerce.store` hỗ trợ COD; thêm 2 mẫu thông báo.

### 6.9 Kiểm thử

- **IT BE:**
  - Đặt COD: không có hạn thanh toán, trạng thái `PENDING_CONFIRMATION`, hàng được giữ.
  - `pay` cho đơn COD trả 409.
  - Xác nhận đơn; khách hủy và lễ tân hủy đều nhả giữ hàng.
  - Bàn giao COD: trừ FEFO cùng transaction với `SHIPPED`; thiếu lô hợp lệ trả 400 `BR-BH-09` và không ghi gì.
  - Giao thành công: Order `PAID` + `paid_at`, kho không đổi thêm.
  - Đóng đơn giao hỏng: `SALE_REVERT` cộng đúng các lô đã xuất, đúng số lượng; hàng bán lại được; gọi lại không cộng lần hai.
  - Đơn `GATEWAY` gọi #18 trả 409.
  - Các CHECK mới (`SchemaMigrationIT`); ST10 bỏ qua đơn COD; ST12 đưa đơn COD sang `COMPLETED`.
- **Đột biến:** bỏ `consumeReservation` ở bước bàn giao COD; hoàn ở #18 vào lô khác lô đã xuất; bỏ chặn idempotent của `revertSale`; cho đơn `GATEWAY` đi qua #18. Mỗi đột biến phải làm ít nhất một ca đỏ.
- **Vitest FE:** trang đặt hàng với hai phương thức; chi tiết đơn theo phương thức; nút trên màn lễ tân theo trạng thái; quét không có emoji.
- **E2E T76:** thêm luồng COD.

## 7. Thứ tự làm

1. **A trước:** đặc tả đã duyệt và T65 trễ hạn. A và B cùng sửa `OnlineOrder`, FSM và lời gọi `consumeReservation` / `OnlineSalesOrderApi.markPaid`, nên làm tuần tự để tránh xung đột.
2. ADR cho B → Hiến duyệt.
3. BE của B (migration, FSM, service, hợp đồng) → FE của B.
4. Cập nhật docs:
   - 08 §B: thay A4, sửa BR-BH-08…12, FSM #14, mục dữ liệu.
   - 01: mô tả UC62, UC64, UC65.
   - `shop-v1` qua generator.
   - `time.md`: thêm dòng task.
   - Báo cáo: sửa luồng đặt hàng sau khi xong.

## 8. Để người cài quyết

- Mã lỗi và thứ tự lỗi chi tiết của endpoint hủy dành cho lễ tân (theo khuôn ADR-0146 F3).
- Cách đồng bộ trang cổng giả lập với `FakeGatewayClient` (mục 5).
- Có tách `OnlineOrderAssembler` ngay bây giờ không (ADR-0146 hẹn tách khi có consumer thứ ba).
- Số ADR và số migration cụ thể (kiểm lúc làm).

## 9. Rủi ro chấp nhận

- Đơn COD chưa xác nhận giữ hàng không hạn, nếu lễ tân bỏ qua. Đơn hiện trong danh sách việc cần làm; chưa có job tự hủy.
- Khách đặt COD rồi từ chối nhận: chi phí vận chuyển nằm ngoài hệ thống.
- Giữa bàn giao và hoàn hàng (#18), hàng của đơn COD hỏng không nằm trong tồn hệ thống, dù đơn vị vận chuyển có thể đã trả hàng về. Lễ tân phải đóng đơn đúng lúc nhận lại hàng.
- Đơn trả trước vẫn giữ các lỗ hổng của ADR-0156: không hủy hay hoàn tiền sau khi đã `PAID`, và đơn `DELIVERY_FAILED` hết lượt giao lại không có lối ra.
