from lib import Module

m = Module(
    key="payment", title="Online Payment API v1 (tầng 3)", codes="TG (thanh toán online)", owner="BE-2",
    sources="01 UC63, ST11; 08-tang3-be2-spec.md §C (BR-TG-06…09; 03 #15 Giao dịch thanh toán online); 05 bổ sung payment_transactions",
    intro="Tạo giao dịch thanh toán online cho đơn, nhận kết quả từ cổng (callback). Trung lập với cổng: chọn VNPay / ZaloPay / MoMo là việc của nhóm. **Đặc tả bổ sung GĐ2, đã duyệt ở T54 (Hiến, 5/11/2026). #1–#3 cài ở UC63 (ADR-0159, một merchant VNPay cho cả chuỗi; BE-1 viết cho BE-2, chờ BE-2 xác nhận). #4–#6 (đối soát, ST14) bỏ ở ADR-0162.**",
    frozen=[
        "Đăng ký sandbox, mã website (`vnp_TmnCode`) và khóa bí mật là cấu hình môi trường (`PAYMENT_*`, `docs/payment-gateway-setup.md`), không nằm trong hợp đồng này. Callback theo đúng định dạng IPN của VNPay (ADR-0159).",
        "ST11 (hết hạn giao dịch) là tác vụ hệ thống, không có endpoint. Không có đối soát với cổng (ST14 bỏ ở ADR-0162): kết quả thanh toán chỉ tin từ IPN.",
        "Không có hoàn tiền (ADR-0156): giao dịch thành công về muộn chỉ được ghi log, xử lý tay (ADR-0162).",
    ],
    tags={
        "Online payment": "Thanh toán đơn online của tôi (UC63)",
        "Gateway callback": "Kết quả do cổng thanh toán gọi về (S02)",
    },
    security=[
        "`POST /me/online-orders/{onlineOrderId}/pay` chỉ CUSTOMER và chỉ đơn của mình; đơn người khác trả 404 (ADR-0006).",
        "Callback là **công khai** (ADR-0005) nhưng chỉ xử lý khi chữ ký HMAC-SHA512 (`vnp_SecureHash`) hợp lệ và `vnp_TmnCode` đúng mã website của hệ thống; idempotent theo `vnp_TxnRef`. Chữ ký sai trả `RspCode 97` và không ghi gì ngoài log (BR-TG-07). Khóa bí mật của cổng chỉ ở biến môi trường.",
        "Số tiền cổng báo phải khớp số tiền giao dịch; lệch thì `FAILED` (`RspCode 04`) và ghi log, không tự đánh dấu đơn đã trả (BR-TG-08).",
    ],
    assumptions=[
        ("A1", "Callback theo định dạng IPN của VNPay (GET, tham số `vnp_*`, phản hồi `{RspCode, Message}` không bọc envelope); đổi cổng thì đổi endpoint này", "IPN thật của VNPay là GET và chờ RspCode (ADR-0159, thay dạng chung `GatewayCallbackRequest` của bản T54)"),
        ("A2", "Chỉ một cổng được tích hợp ở GĐ2", "YAGNI; 08 §C"),
        ("A3", "Khách quay lại từ cổng thì giao diện hỏi `GET /me/payment-transactions/{id}` (không tin tham số trên URL quay về)", "Kết quả chỉ tin từ callback đã ký"),
    ],
    questions=[
        ("Q1", "Chọn VNPay, ZaloPay hay MoMo và đăng ký tài khoản sandbox", "Đã chốt: VNPay; đăng ký sandbox là phụ thuộc bên ngoài (08 §G, ADR-0137)", "time.md T65"),
        ("Q2", "Có giới hạn IP của cổng được gọi callback không", "Đã chốt: không allowlist IP, tin chữ ký HMAC-SHA512 + số tiền + idempotent (08 §G, ADR-0137 D4)", "BR-TG-07"),
        ("Q3", "Cổng có hỗ trợ hủy phiên chưa thanh toán không", "Đã chốt: VNPay không hủy được phiên; giao dịch hết hạn bằng ST11 (08 §G, ADR-0137 D3)", "03 #15 Giao dịch#5"),
    ],
)

m.param("OnlineOrderId", "onlineOrderId", "path", "int64")
m.param("TransactionId", "transactionId", "path", "int64")

m.schema("PaymentTransactionStatus", None, enum=["PENDING", "SUCCEEDED", "FAILED", "EXPIRED", "CANCELLED"], desc="03 #15")
m.schema("PaymentSession", {
    "transactionId": "int64", "code": "string|Mã tham chiếu gửi cổng", "amount": "money|Tiền hàng + phí vận chuyển (BR-TG-06)",
    "redirectUrl": "url|Địa chỉ chuyển khách sang cổng", "expiresAt": "datetime|Bây giờ + 15 phút [CFG] (BR-TG-09)",
})
m.schema("VietQrInfo", {
    "qrImageUrl": "url|URL ảnh QR VietQR QuickLink", "bankBin": "string|Mã BIN ngân hàng nhận",
    "bankName": "string|Tên ngân hàng nhận", "accountNo": "string|Số tài khoản nhận",
    "accountName": "string|Tên chủ tài khoản nhận", "transferContent": "string|Nội dung chuyển khoản bắt buộc (TT...)",
})
m.schema("PaymentTransaction", {
    "transactionId": "int64", "onlineOrderId": "int64", "status": "ref:PaymentTransactionStatus", "amount": "money",
    "expiresAt": "datetime", "paidAt": "datetime?", "failureReason": "string?",
    "vietQr": "ref:VietQrInfo?|Thông tin chuyển khoản VietQR (chỉ có với giao dịch VIETQR)",
})
m.schema("SepayWebhookPayload", {
    "id": "int64?", "gateway": "string?", "transactionDate": "string?", "accountNumber": "string?",
    "code": "string?", "content": "string?", "transferType": "string?", "transferAmount": "int64?",
    "referenceCode": "string?", "description": "string?",
})
m.schema("SepayWebhookAck", {
    "success": "bool", "message": "string",
})
m.schema("VnpayIpnAck", {
    "RspCode": "string|00 đã ghi nhận · 01 không thấy giao dịch · 02 đã xử lý trước đó · 04 sai số tiền · 97 sai chữ ký · 99 lỗi khác (VNPay gọi lại)",
    "Message": "string|Mô tả ngắn",
})

CUS = "CUSTOMER, chỉ đơn của mình"

m.op("post", "/me/online-orders/{onlineOrderId}/pay", "payOnlineOrder", "Bắt đầu thanh toán đơn online", "Online payment", "UC63",
     "BR-TG-06, 09, 11", "A02", CUS, "— → PENDING (Giao dịch#1)", resp="PaymentSession", status=201,
     path_params=["OnlineOrderId"], errors=(400, 401, 403, 404, 409),
     err_desc={400: "`BR-TG-06` đơn đã quá hạn thanh toán (`BR-BH-12`)",
               409: "Đơn không ở `PENDING_PAYMENT` · đã có giao dịch `PENDING` (`BR-TG-06`)"},
     notes="Giao diện chuyển khách tới `redirectUrl`. Kết quả chỉ tin từ callback đã ký (A3).")
m.op("get", "/me/payment-transactions/{transactionId}", "getMyPaymentTransaction", "Trạng thái giao dịch của tôi",
     "Online payment", "UC63", "BR-TG-06", "A02", CUS, resp="PaymentTransaction", path_params=["TransactionId"],
     errors=(400, 401, 403, 404), err_desc={404: "Không tìm thấy giao dịch — cả khi thuộc người khác"},
     notes="Trang kết quả sau khi quay lại từ cổng hỏi endpoint này.")
m.op("get", "/public/payment-gateway/callback", "receivePaymentGatewayCallback", "Nhận kết quả thanh toán từ cổng",
     "Gateway callback", "UC63", "BR-TG-07, 08, 09", "S02", "Public, kiểm chữ ký",
     "PENDING → SUCCEEDED / FAILED (Giao dịch#2, #3)", resp="VnpayIpnAck", public=True, bare=True,
     query=["vnp_TmnCode!=string|Mã website, phải bằng PAYMENT_MERCHANT_CODE",
            "vnp_TxnRef!=string|Mã tham chiếu giao dịch của hệ thống (`code`)",
            "vnp_Amount!=string|Số tiền × 100", "vnp_ResponseCode!=string", "vnp_TransactionStatus=string",
            "vnp_TransactionNo=string|Mã giao dịch phía VNPay", "vnp_PayDate=string|yyyyMMddHHmmss giờ Việt Nam",
            "vnp_SecureHash!=string|HMAC-SHA512 trên mọi tham số `vnp_*` còn lại"],
     errors=(), idem="Có",
     notes="IPN của VNPay: luôn HTTP 200 với `{RspCode, Message}` (không bọc envelope, không có lỗi 4xx). Idempotent theo mã tham chiếu: gọi lại sau khi đã ghi trả `02` và không đổi gì. Số tiền lệch → `FAILED`, `04` (BR-TG-08). Lỗi giữa chừng → rollback, `99`, VNPay gọi lại.")
m.op("post", "/public/payment-gateway/sepay-webhook", "receiveSepayWebhook", "Nhận webhook biến động số dư SePay (VietQR)",
     "Gateway callback", "UC63", "BR-TG-07, 08", "S02", "Public, kiểm header `Authorization: Apikey`",
     "PENDING → SUCCEEDED / FAILED (Giao dịch#2, #3)", body="SepayWebhookPayload", body_optional=True,
     resp="SepayWebhookAck", public=True, bare=True, errors=(), idem="Có",
     notes="SePay gọi POST kèm `Authorization: Apikey <SEPAY_WEBHOOK_API_KEY>`. Tách mã `TT...` từ `code` / `content` / `description`, kiểm tra `transferType = in` và số tiền khớp rồi áp dụng cùng `PaymentOutcomeApplier`.")
