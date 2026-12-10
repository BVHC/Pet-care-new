# Kết luận và hướng phát triển

> Trạng thái: đồng bộ theo mã nguồn và cơ sở dữ liệu thử nghiệm (`petcare_seed`) ngày 09/12/2026; phần thống kê kiểm thử hồi quy toàn cục vẫn giữ mốc tạm từ [`00-so-lieu.md`](./00-so-lieu.md) đến khi chạy chốt ở T84.

## Kết quả đạt được

Hệ thống **PetCare** đã cài đặt hoàn chỉnh các luồng nghiệp vụ cốt lõi của chuỗi phòng khám thú y ở giai đoạn 1 (tiếp nhận, khám bệnh, tiêm phòng, lưu trú, bán hàng, thu ngân, kho và báo cáo) cùng các phân hệ mở rộng tầng 3 (nhân sự, nội trú, mua hàng trực tuyến) và **phân hệ AI** (`17` endpoint theo hợp đồng `ai-v1`, `40` quy tắc `BR-AI-01…40`, `5` use case `UC90–UC94`, `3` tác vụ nền `ST22, ST23, ST25`):

- **Chatbot tư vấn và tra cứu (UC90, UC91):** Kết hợp truy hồi ngữ nghĩa `pgvector` (768 chiều, ngưỡng `τ = 0,72`) với chuỗi lớp chặn an toàn bốn tầng (che PII/tên thú, từ khóa cấp cứu và rủi ro y khoa có xác nhận LLM `guard_llm_check_enabled`, kiểm tra bệnh án, hậu kiểm liều lượng và chống lộ lời nhắc). Ở phiên đăng nhập, chatbot định tuyến tất định `5` ý định cá nhân (lịch hẹn, lịch tiêm, gợi ý sản phẩm, lưu trú, đơn hàng online), ghi nhớ `activePetId` giữa các lượt hỏi và trả trực tiếp giá dịch vụ, giá sản phẩm kèm thẻ dẫn `/shop/:id` hoặc thông tin chi nhánh từ cơ sở dữ liệu (`business_intent_enabled = true`).
- **Gợi ý cá nhân hóa và sản phẩm mua kèm (UC92, UC94):** Thuật toán lai tất định (`reco-v2.0`) kết hợp thuộc tính (`A`), lịch sử mua/dùng dịch vụ (`H`), độ phổ biến (`P`), đồng xuất hiện mua chung (`C` khi `sharedOrders >= 3`) và điểm thưởng tương tác nhẹ (`+2 CLICKED`, `+4 ADDED_TO_CART`), kèm bộ lọc cứng dị ứng (`pet_allergies`), nhắc chăm sóc ngoài cache (`CareReminderService`) và khối *"Thường mua kèm & sản phẩm tương tự"* tại trang chi tiết sản phẩm `/shop/:id`. Dữ liệu thử nghiệm `petcare_seed` đã phủ `112/112` sản phẩm `GOODS` không kê đơn và `5/5` dịch vụ thẩm mỹ.
- **Kiểm thử tự động phân hệ AI:** Đạt `705/705` ca unit test backend (gồm bộ ca vàng `24` ca `RecoGoldenSetTest`) và `180/180` ca test frontend liên quan (`ProductDetailPage`, `ai.mock`), cùng kiểm tra khớp 1-1 hợp đồng OpenAPI (`check-contracts`).

## Hạn chế

- **Thẩm định chuyên môn y khoa:** Kho tri thức demo (`46` tài liệu `PUBLISHED`, `80` đoạn) dùng nhãn người rà soát giả định cho mục đích trình diễn, chưa được bác sĩ thú y thật thẩm định; bộ câu hỏi đánh giá không chứng minh an toàn y khoa tuyệt đối.
- **Dữ liệu và đo tải thực tế:** Chưa triển khai cho người dùng thật và chưa đo chịu tải đồng thời ở quy mô sản xuất; dữ liệu mua kèm demo là dữ liệu tạo mẫu và một số phân hệ tầng 3 theo Bảng S.2 vẫn đang ở lớp mô phỏng.
- **Hạ tầng và dịch vụ ngoài:** Nhà cung cấp Gemini hiện chạy bằng khóa gói miễn phí (giới hạn tốc độ và có khả năng lưu dữ liệu cải thiện sản phẩm nếu không chuyển gói trả phí); cổng thanh toán mới kiểm thử ở môi trường sandbox.

## Hướng phát triển

- **Tự tối ưu trọng số gợi ý từ phản hồi thực (Bandit / Learning-to-Rank):** Khai thác bảng `ai_reco_events` (hiện đã ghi `SHOWN`, `CLICKED`, `DISMISSED`, `ADDED_TO_CART` cùng `weights` và `algorithm_version`) để thử nghiệm đa bộ trọng số trực tuyến bằng **Multi-Armed Bandit (Thompson Sampling)** hoặc huấn luyện định kỳ mô hình **Learning-to-Rank (LightGBM / LambdaMART)** tối ưu chỉ số NDCG@K và CTR khi hệ thống có đủ dữ liệu tương tác thật, tránh nhiễu ở giai đoạn cold-start.
- **Cá nhân hóa sâu hơn tại cửa hàng:** Áp dụng lọc dị ứng theo thú đang chọn ngay trên khối mua kèm tại `/shop/:id` cho khách đã đăng nhập và bổ sung đa dạng hóa kết quả (MMR) để tránh gợi ý nhiều sản phẩm cùng một dòng nhãn hàng.
- **Hoàn thiện và đưa vào vận hành thực tế:** Bổ sung các module tầng 3 còn lại, mời bác sĩ thú y rà soát toàn bộ kho tri thức rủi ro vừa/cao, chuyển khóa AI sang gói trả phí có cam kết bảo mật và thực hiện đo tải hệ thống trước khi golive.
