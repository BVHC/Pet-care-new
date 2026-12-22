# Thiết kế: Gợi ý cá nhân hoá v2 (UC92) — nâng từ "chấm điểm theo hồ sơ" lên "an toàn, đúng thời điểm, giải thích được, học từ phản hồi"

**Ngày:** 2/12/2026 · **Trạng thái:** Hiến duyệt 3/12/2026 (§8: câu 1 duyệt tự sửa module BE-1 / BE-2; câu 2 không thêm công tắc đồng ý; câu 3 không làm BCS nên bỏ S5b) · **Hướng đã chọn:** "Sâu, bỏ LightFM" (Hiến ủy quyền chọn mức làm, không ràng hạn nộp: "chỉ cần làm tốt nhất"); **thu hẹp ngày 3/12 theo 5 tiêu chí: xem §0, §0 thắng khi mâu thuẫn với các mục dưới**

**Người đọc:** Hiến (FE-1, chủ module `ai`) và người sẽ lập kế hoạch cài đặt; BE-1 / BE-2 đọc §7 vì có lát cắt chạm module của họ.

**Liên quan:** `docs/07-ai-subsystem.md` (§1.2 nguyên tắc 7 dòng 65; §4.4 BR-AI-18…23 dòng 137–142; §7 dòng 334–390; §11 hợp đồng chéo), ADR-0133 (UC92 / UC94 hiện tại), `docs/06-module-contracts.md` §6b, `docs/api/generator/m_ai.py`, bản đề xuất tham khảo do Hiến dán ngày 2/12 (gợi ý 3 tầng: luật lọc, chấm điểm, LLM giải thích).

Số kế tiếp theo cây làm việc local ngày 2/12 (kiểm lại `origin/dev` trước khi lấy, từng va số): BR-AI-36 · ADR-0165 · Flyway V69 · I-13 (07 §11) · 06 §6b #27.

---

## 0. Phạm vi chốt ngày 3/12/2026 (thay thế các mục S1, S5, S7 bên dưới)

Hiến giao cho tác giả chọn phương án "đủ 5 tiêu chí": bộ lọc an toàn chặt chẽ · thuật toán minh bạch · kết quả giải thích được · feedback đo lường được · kiểm thử có tiêu chí rõ ràng.

**Chọn:** S3 (dị ứng) → S9 (phiên bản thuật toán + lý do có cấu trúc, mục mới) → S4 (sự kiện + thống kê) → S2 (nhắc) → S6 (đồng xuất hiện) → S8 (bộ ca vàng + đo offline). S0a song song; S0b ghi 5433 sau S6.
**Bỏ:** S1 (giới tính / triệt sản), S5a, S5b (cân nặng, BCS). **S7 (Gemini diễn đạt lại) chuyển thành hướng phát triển:** nó không phục vụ tiêu chí nào trong 5, và câu do mô hình viết khó truy ngược về dữ liệu hơn câu mẫu, nên làm yếu tiêu chí 3.
**Giữ lại từ S1:** sửa lỗi "cùng danh mục chỉ tính đơn mua đúng loài", gộp vào S3.
**Trung thực về loại lát:** S2 (nhắc) và S6 (đồng xuất hiện) là tính năng giá trị, không phải lát phục vụ tiêu chí; xếp sau các lát mang tiêu chí.

### 0.1 Ma trận nghiệm thu (nguồn sự thật của "xong")

| # | Tiêu chí | Cơ chế | Test | Ngưỡng đạt |
|---|---|---|---|---|
| 1 | Bộ lọc an toàn chặt chẽ | `RecoSafetyFilter`; lọc trước khi chấm điểm | Test bất biến vét cạn trên dị nguyên × sản phẩm × {edible, đã xác minh, nhãn thành phần}, chạy ở **BE và ở Vitest trên `ai.mock.ts`** (mock nhân bản engine, không có test này thì demo chế độ mock vẫn có thể hiện mục không an toàn) | 0 vi phạm |
| 2 | Thuật toán minh bạch | Công thức tường minh + trọng số [CFG]; `algorithmVersion` và ảnh chụp trọng số trong phản hồi và trong sự kiện | Cùng đầu vào + `MutableClock` thì phản hồi y hệt; đổi một trọng số thì ảnh chụp đổi | Trùng khớp từng byte; ảnh chụp đúng |
| 3 | Kết quả giải thích được | `RecoReasonGenerator`: mã lý do + tham số, rồi dựng câu; `safetyNotes` có mã + số lượng | Mọi mục có ≥ 1 lý do; mọi tham số của lý do có trong dữ kiện đầu vào; `safetyNotes` đếm đúng mọi mục bị ẩn | 100 % |
| 4 | Feedback đo lường được | `ai_reco_events`: SHOWN (khử trùng lặp theo thú+mục+ngày), CLICKED, DISMISSED, ADDED_TO_CART; endpoint thống kê chỉ đọc cho SUPER_MANAGER | IT dựng sẵn số sự kiện đã biết, kiểm CTR, tỉ lệ ẩn, tỉ lệ thêm giỏ theo nhóm và theo phiên bản | Khớp chính xác |
| 5 | Kiểm thử có tiêu chí rõ ràng | Chính bảng này + bảng đột biến trong ADR từng lát + bộ ca vàng | Mọi đột biến bị bắt; bộ ca vàng 20–30 ca do tác giả soạn **từ luật nghiệp vụ, trước khi cài S3**, Hiến duyệt; báo cáo ghi là "nhóm lập", không phải bác sĩ thú y thẩm định | 0 vi phạm an toàn; ≥ N / M mục kỳ vọng nằm trong top 6 (N, M chốt khi Hiến duyệt bộ ca) |

**Không tuyên bố Precision@K, Recall@K hay NDCG@K là bằng chứng chất lượng:** không có người dùng thật, nên các số đó trên dữ liệu giả vòng tròn. Bộ ca vàng và các bất biến an toàn là bằng chứng trung thực; đo offline trên dữ liệu giả chỉ ghi là kiểm tra hợp lý.

### 0.2 Phạm vi của tuyên bố an toàn

Bộ lọc chỉ phủ **dị nguyên đã khai báo**, chỉ trong nhóm PRODUCT của UC92. Không phủ dị ứng ghi dạng chữ trong bệnh án, chat (UC90) hay bán lẻ POS. Giao diện không bao giờ viết "an toàn".

### 0.3 Thứ tự kiểm của bộ lọc dị ứng (chính thức; thay các diễn đạt ở S3 và §11.1)

Thú có ≥ 1 dị ứng khai báo thì với mỗi sản phẩm, theo thứ tự:
1. Nếu nhãn thành phần của hồ sơ item **giao** với dị nguyên của thú, **ẩn** (kể cả khi `edible=false`, ví dụ dầu gội gắn nhãn có dị nguyên).
2. Ngược lại, nếu không (`edible=false`) và không (`ingredients_verified=true`) thì **ẩn** (thành phần chưa biết).
3. Ngược lại: hiện.
Mọi mục bị ẩn đều tính vào `safetyNotes`. `c_max` tính trước lọc, nên ẩn một mục không làm đổi điểm mục còn lại.

### 0.4 Công thức

Dịch vụ: `100 × (0,5·A + 0,3·H + 0,2·P)` (không đổi). Sản phẩm khi đủ dữ liệu mua chung: `wC = 0,2` và ba trọng số còn lại nhân 0,8, tức **0,4 / 0,24 / 0,16 / 0,2**. Không đủ ngưỡng thì bỏ C và về đúng **0,5 / 0,3 / 0,2** như hôm nay (không chuẩn hóa lại theo kiểu làm đổi điểm hiện có). A, H, P giữ nguyên định nghĩa của `docs/07` §7.3; không đổi nghĩa chữ cái.

---

## 1. Ý định và vì sao

UC92 hiện là một engine luật tất định: điểm = 100×(0,5·A + 0,3·H + 0,2·P) (A = khớp hồ sơ item, H = lịch sử dùng / mua lại, P = độ phổ biến 90 ngày theo cohort), lý do là câu mẫu, không LLM, không đọc dị ứng / bệnh án / lịch tiêm / giới tính, không ghi nhận phản hồi. Nó đúng và kiểm chứng được (74 đột biến bị bắt), nhưng với người dùng và hội đồng nó chưa trả lời được ba câu: *"gợi ý này có an toàn cho thú của tôi không?"*, *"sao bây giờ lại gợi ý?"*, *"hệ thống có học gì từ việc tôi bỏ qua nó không?"*.

Mục tiêu v2: trả lời cả ba bằng cơ chế **tất định, kiểm thử được, giải thích được**, và chỉ thêm LLM ở chỗ nó an toàn (diễn đạt lại).

## 2. Mục tiêu · không mục tiêu · phản mục tiêu

**Mục tiêu**
- Bộ lọc an toàn cứng theo dị ứng (không bù được bằng điểm).
- Nhóm **nhắc chăm sóc** đúng thời điểm (tiêm, tái khám, sinh nhật) tách khỏi danh sách xếp hạng.
- Dùng thêm tín hiệu đã có mà engine bỏ qua: giới tính, triệt sản, đơn mua đúng loài.
- Nhật ký + phản hồi ("Không phù hợp" ẩn mục đó), đo được tỉ lệ click theo nhóm.
- Câu lý do thân thiện qua LLM, nhưng chỉ diễn đạt lại dữ kiện đã có, luôn có đường lui về câu mẫu.
- Tín hiệu mềm từ chuỗi cân nặng và BCS (do bác sĩ nhập), đồng xuất hiện "khách mua A cũng mua B" bằng SQL.
- Bộ đo offline và dữ liệu demo đủ để *nhìn thấy* khác biệt.

**Không mục tiêu**
- LightFM / bất kỳ mô hình học máy huấn luyện nào (lý do §3).
- Nhận dạng giống bằng ảnh (Swin), kiểm thành phần bằng BERT, embedding "sản phẩm tương tự" (không cần: danh mục + đồng xuất hiện đủ cho cross-sell).
- Wishlist / theo dõi lượt xem sản phẩm (Hiến đã cố ý bỏ: `/favorites` trả 404).
- Module `recommendation/` mới với 6 service + 3 engine: đưa vào module `ai` hiện có, không tạo tầng trừu tượng.

**Phản mục tiêu (nếu xảy ra thì coi là hỏng dù test xanh)**
- Gợi ý / nhắc nhắc tới thuốc, liều, chẩn đoán, hoặc kết luận "thừa cân / béo phì" từ cân nặng.
- LLM quyết định mục nào được hiện hoặc thứ tự xếp hạng.
- Câu lý do nêu sự kiện không có trong dữ liệu (ví dụ "vì thú dị ứng gà" khi không có bản ghi dị ứng).
- Hiện "an toàn" khi thật ra chỉ là *chưa khai báo dị ứng*.

## 3. Các hướng đã cân nhắc

| Hướng | Nội dung | Được / mất |
|---|---|---|
| A. Mỏng | Dùng tín hiệu có sẵn, nhóm nhắc chăm sóc, câu lý do mới | Nhanh, không nhập tay thêm; không có an toàn dị ứng, không có phản hồi |
| B. Vừa | A + dị ứng + nhật ký/phản hồi | Phần demo thấy rõ nhất; chưa có tín hiệu cân nặng, LLM, đồng xuất hiện |
| **C. Sâu, bỏ LightFM (chọn)** | B + BCS/cân nặng + đồng xuất hiện + LLM diễn đạt + đo offline | Đủ "an toàn, thời điểm, giải thích, học"; tốn nhất, chạm module BE-1 / BE-2 |
| D. Nguyên bản đề xuất dán | Module mới, LightFM làm sidecar Python | Loại: xem dưới |

**Vì sao chọn C:** "tốt nhất" cho một đồ án bảo vệ là mỗi phần đúng, có test, giải thích được, không phải phạm vi lớn nhất. C là mức tối đa mà mọi lát cắt còn kiểm chứng được bằng test tất định.

**Vì sao loại D / LightFM:**
- Cần ma trận tương tác; dump demo có 72 thú và gần như không có lượt khám / đơn / mũi tiêm. Vài chục tương tác thì WARP học ra nhiễu.
- LightFM 1.17 phát hành 20/3/2023, không bảo trì, không hỗ trợ Python 3.12, build lỗi trên Windows (fork `lightfm-next` cũng chưa hỗ trợ Windows).
- BE là Java monolith: sidecar Python thêm một dịch vụ cần triển khai và giám sát.
- Thay bằng đồng xuất hiện (item-item lift) bằng SQL: cùng ý tưởng collaborative filtering, không thêm dịch vụ. LightFM ghi vào báo cáo như hướng phát triển.

**Repo `ArthiKontham/Pet-breed-identification-and-product-recommender`** (đã đọc README): đồ án sinh viên, 0 sao, 11 commit, không license; gợi ý chỉ là cosine similarity giữa văn bản hồ sơ thú và mô tả sản phẩm, không có công thức điểm, không lọc dị ứng, không giải thích. Không có gì để port; chỉ xác nhận hướng "so khớp theo thuộc tính có cấu trúc" của mình (UC94) chặt hơn.

## 4. Nguyên tắc xuyên suốt (ràng buộc cho mọi lát cắt)

1. **Dữ kiện, rồi điểm, rồi lý do.** Lý do sinh từ đúng các dữ kiện đã dùng để chấm. LLM (lát S7) chỉ diễn đạt lại danh sách dữ kiện đó.
2. **An toàn là lọc cứng, thiếu dữ liệu không đồng nghĩa an toàn.** Xem chính sách thành phần chưa rõ ở S3.
3. **Hai loại kết quả khác nhau:** `items` (3 nhóm có điểm: GROOMING / BOARDING / PRODUCT, như cũ) và `reminders` (nhắc chăm sóc, không điểm, xếp theo độ khẩn). Không trộn nhắc vào điểm.
4. **Trường mới chỉ thêm, không đổi nghĩa trường cũ** (FE cũ vẫn chạy). Mock FE không được lỏng hơn BE, theo đúng thứ tự lỗi của hợp đồng.
5. **Khóa cache:** `RecommendationService.trace()` (dòng 168–175) hiện chỉ gồm loài, giống, ngày sinh, cân, lịch sử dịch vụ, lưu trú, mua hàng. Mọi đầu vào mới (giới tính, triệt sản, dị ứng, mục đã ẩn, trạng thái tiêm, cân / BCS) **phải** vào `trace()` hoặc xóa cache khi ghi; nếu không, mục vừa ẩn vẫn hiện tới 10 phút. Cache là `ConcurrentHashMap` mỗi tiến trình: ghi từ instance khác không xóa được, nên ưu tiên đưa vào khóa.
6. **Hỗ trợ y tế giữ nguyên ranh giới BR-AI-18:** không thuốc / vaccine / kê đơn / dịch vụ MEDICAL được *gợi ý như sản phẩm*. Nhắc chăm sóc được phép vì nó chỉ *nhắc lịch đã có trong hồ sơ hệ thống* và dẫn tới trang đặt lịch (S2), không đề xuất thuốc hay liều.
7. **UI:** icon lucide-react, không emoji (Hiến, 7/11).
8. **LLM có chi phí và riêng tư:** xem S7.

## 5. Các lát cắt (làm lần lượt; mỗi lát có thiết kế chi tiết riêng khi tới lượt)

Thứ tự theo giá trị demo và phụ thuộc. Mỗi lát: nội dung · đụng đâu · nghiệm thu.

### S0. Dữ liệu demo (điều kiện tiên quyết, không phải tính năng)
> Lộ trình 3/12 tách S0 làm hai: S0a chạy sớm trên bản sao cơ sở dữ liệu (song song S1), S0b ghi 5433 một lần sau S7 khi Hiến duyệt. Xem `docs/superpowers/plans/2026-12-03-ai-reco-v2-roadmap.md`.

Dump demo hiện không có lượt khám COMPLETED, đơn hàng, mũi tiêm, bệnh án; lịch hẹn và đặt lưu trú toàn ở tương lai. H và P ở trạng thái cold-start nên mọi nâng cấp đều không hiện ra.
- Làm: kịch bản nạp lịch sử giả cho vài khách có thú khác loài (lượt khám, đơn, mũi tiêm có hạn tiêm sắp / quá, đặt lưu trú đã qua, một thú sinh nhật sắp tới). Nằm trong `FE/scripts/seed-dev/` (gitignored, như `cli-phase2.ts`).
- **Ghi vào DB demo 5433 cần Hiến duyệt riêng và theo quy trình SHARED-CHANGES; không tự xóa dữ liệu thử hiện có.** Mọi dữ liệu gắn nhãn "giả định cho demo".
- Nghiệm thu: thú A có điểm H > 0 và lý do "đã X ngày kể từ lần dùng gần nhất"; thú B có mũi tiêm quá hạn (tiền đề S2).

### S1. Dùng tín hiệu sẵn có mà engine bỏ qua — BỎ (§0); chỉ giữ sửa lỗi "cùng danh mục theo loài", gộp vào S3
- Thêm `sex` và `neutered` (ba trạng thái: không quan tâm / có / không) vào tiêu chí hồ sơ item (`ai_item_profiles`, Flyway V69; UC94 sửa form + cột). Thú thiếu dữ liệu: tiêu chí không đánh giá được, như quy tắc hiện tại (BR-AI-20).
- Quy đơn mua về đúng loài: H của sản phẩm chỉ tính đơn có hồ sơ item cùng loài với thú (hoặc item không giới hạn loài). `orders` không có `pet_id` (Q4 ADR-0133), nên nhà nhiều thú đang trộn lịch sử mua.
- Đưa `sex`, `neutered` vào `trace()`.
- Spec: sửa BR-AI-20 / 21, §7.3 (ví dụ Mochi 92,0 / loại / 37,0 giữ nguyên nếu hồ sơ item không đặt tiêu chí mới); ADR-0165 thay thế phần tương ứng của ADR-0133.
- Nghiệm thu: cùng thú, đổi `neutered` thì danh sách thức ăn đổi; nhà có chó + mèo, đơn mua thức ăn mèo không làm đổi H của sản phẩm chó (IT + đột biến).

### S2. Nhắc chăm sóc (nhóm riêng, không điểm)
- Nguồn dữ liệu: tiêm = tái dùng `VaccinationSummaryService` (đã có trong `ai`; trạng thái OVERDUE / DUE_SOON, `nextDueDate`); sinh nhật = `birth_date` (trong N ngày tới); tái khám = `medical_records.follow_up_date` (**chưa có API đọc chéo module**, cần một method mới ở module visit, BE-1: xem §7). Không dùng `care_tasks` làm nguồn: `CareTaskApi` chỉ có create / cancel, và task DUE chỉ sinh cho hồ sơ không email.
- Phản hồi thêm mảng `reminders[]` (loại, nhãn, hạn, mức khẩn, đích dẫn tới trang đặt lịch). Thứ tự khẩn: tiêm quá hạn, tái khám đến hạn, tiêm sắp đến, sinh nhật.
- Spec: sửa BR-AI-18 theo ranh giới ở §4.6 (nhắc ≠ gợi ý); nguyên tắc 7 không đổi ở lát này.
- Nghiệm thu: thú có mũi tiêm quá hạn hiện thẻ nhắc đầu trang kèm ngày hạn; thú đủ mũi không hiện thẻ; không câu nào nêu thuốc / liều (test chuỗi cấm) (IT).

### S3. Dị ứng: bộ lọc an toàn cứng (thứ tự kiểm chính thức ở §0.3; thêm sửa "cùng danh mục theo loài" từ S1; `safetyNotes` là mã + số lượng ngay từ đầu)
- Phía thú: bảng `pet_allergies` (thú, nhãn dị nguyên từ danh sách cố định: gà, bò, cá, ngũ cốc, sữa…, ghi chú ngắn, người khai, ngày). **Đặt ở module `customer` (pets), không đặt trong bảng `ai_*`**, vì bác sĩ và lễ tân cũng cần dữ liệu này. Chủ thú khai ở form thú cưng; vai trò được sửa khác (VET?) là quyết định ở §8.
- Phía sản phẩm: thêm vào `ai_item_profiles` các nhãn thành phần và cờ "đã xác minh thành phần" + "là thức ăn / đồ ăn vặt". UC94 sửa form.
- Quy tắc: sản phẩm chứa nhãn thú dị ứng thì loại, không bù bằng điểm. Thú có ≥ 1 dị ứng thì sản phẩm là đồ ăn mà chưa xác minh thành phần cũng bị loại (thiếu dữ liệu không đồng nghĩa an toàn). Hiện thông báo "đã ẩn N mục do dị ứng đã khai báo / chưa có thông tin thành phần" (mảng `safetyNotes[]`), và nếu thú chưa khai dị ứng thì nói "chưa có dị ứng nào được khai báo", không nói "an toàn".
- Nghiệm thu: Buddy khai dị ứng gà thì mọi mục chứa gà biến mất dù điểm cao; đồ ăn chưa xác minh thành phần biến mất, đồ chơi vẫn hiện; xóa dị ứng thì mục quay lại (cache đúng); câu thông báo đúng số lượng (IT + đột biến lên bộ lọc).

### S4. Nhật ký, phản hồi, và "học" kiểu giải thích được
- Bảng sự kiện `ai_reco_events` (khách, thú, loại / id mục, điểm và lý do chụp lại, loại sự kiện SHOWN / CLICKED / DISMISSED, thời điểm). ADDED_TO_CART / mua / đặt lịch **không** là sự kiện: chuyển đổi suy ra sau bằng cách nối `CLICKED` với đơn / lịch hẹn trong N ngày, để khỏi gắn thêm hook vào module shop / appointment.
- Endpoint ghi sự kiện theo lô (FE gửi SHOWN lúc hiện, CLICKED khi bấm CTA, DISMISSED khi bấm "Không phù hợp").
- DISMISSED ẩn mục đó cho riêng thú đó trong N ngày ([CFG]); vào `trace()`.
- **Riêng tư:** chat log cố ý ẩn danh (BR-AI-24); bảng này gắn khách và thú nên cần một BR mới về thời hạn lưu ([CFG]) và job xóa; quyết định ở §8.
- Nghiệm thu: bấm "Không phù hợp" thì mục biến mất ngay và không quay lại sau khi tải lại (cache đúng); truy vấn thống kê trả tỉ lệ click theo nhóm; sau hết hạn ẩn, mục quay lại.

### S5. Cân nặng theo thời gian và BCS — BỎ (§0; Hiến không làm BCS, chuỗi cân không phục vụ tiêu chí)
- `weight_records` (module `customer`) có chuỗi theo thời gian nhưng `ai` chỉ đọc giá trị mới nhất qua `PetQueryApi.findPetProfile().currentWeightKg`. Cần method đọc lịch sử (BE-2).
- BCS (thang 1–9): thêm cột tùy chọn vào `weight_records`, chỉ hợp lệ khi `source = 'VET'`; bác sĩ nhập cùng lúc ghi cân (`POST /visits/{visitId}/weight` đi qua `MedicalRecordService.recordWeight` rồi `PetApi.recordWeight`); form ghi cân ở panel bác sĩ thêm ô BCS. Chạm BE-1 (visit), BE-2 (customer) và FE.
- Dẫn xuất: BCS ≥ 7 gán thẻ sức khỏe "cần kiểm soát cân" (khớp item có nhãn tương ứng ở UC94); BCS ≤ 3 gán "thiếu cân". **Không** suy ra từ cân nặng đơn thuần. Cân tăng đáng kể trong 90 ngày chỉ tạo câu mềm "cân nặng tăng X % trong 90 ngày, nên hỏi bác sĩ" ở nhắc chăm sóc, không kết luận.
- Nghiệm thu: thú có BCS 8 do bác sĩ nhập thì sản phẩm / dịch vụ kiểm soát cân được cộng điểm kèm lý do ghi rõ "BCS 8 do bác sĩ ghi ngày …"; thú chỉ có cân cao mà không BCS thì không có câu nào gọi là béo phì.

### S6. Đồng xuất hiện ("khách mua A cũng mua B")
- Item-item lift trên `order_lines` của Order PAID, có ngưỡng hỗ trợ tối thiểu ([CFG]); dưới ngưỡng thì thành phần này bằng 0 và trọng số chia lại, để dữ liệu thưa không tạo gợi ý nhiễu. Là thành phần mới của điểm nhóm PRODUCT (hoặc lý do "Khách mua A thường mua thêm"), không thay P.
- Cần một method đọc chéo từ module sales / shop (BE-2): xem §7.
- Nghiệm thu: với dữ liệu S0 có cặp mua chung ≥ ngưỡng thì xuất hiện lý do đồng xuất hiện; giảm dữ liệu dưới ngưỡng thì biến mất (IT).

### S7. LLM diễn đạt lại (Gemini) — HƯỚNG PHÁT TRIỂN, không làm trong đợt này (§0)
- **Đảo ngược có kiểm soát nguyên tắc 7 và BR-AI-22 ("lý do sinh từ mẫu, không LLM")**: cần một ADR riêng (số kế tiếp lúc làm S7; thay thế một phần ADR-0133), sửa `docs/07:65`, BR-AI-22, và `frozen` ở `m_ai.py:8` ("UC91 và UC92 không gọi LLM").
- Câu mẫu vẫn là nguồn sự thật (`reasons[]` giữ nguyên). Thêm `explanation` + `explanationSource` (`TEMPLATE` | `LLM`). Một lần gọi theo lô cho mỗi thú mỗi mục cache, không gọi theo từng mục (trang có tới 18 mục; quota từng là ràng buộc ở T56).
- Chỉ gửi dữ kiện đã dựng (loài, nhóm tuổi, các lý do mẫu); che tên thú theo cơ chế BR-AI-12b sẵn có (`[thú]`), không bao giờ gửi chẩn đoán / ghi chú tự do.
- Kiểm đầu ra: mọi con số và mọi thẻ trong câu phải nằm trong dữ kiện đầu vào; sai hoặc quá thời gian (`ai.llm.timeout_seconds`) thì rơi về câu mẫu và ghi nhận.
- Công tắc [CFG] BOOL, **mặc định tắt cho tới khi đo** (theo mẫu `ai.chat.intent_llm_enabled`, V67; thêm khóa chạm 5 chỗ: `ConfigKey`, migration, bảng 07 §4.6, `identity-admin.mock.test.ts`, mock FE).
- Giới hạn tần suất hiện chỉ gắn vào `POST /public/ai/chat` và `POST /me/ai/chat` (`RateLimitFilter.java:64`); `GET .../recommendations` đang không bị giới hạn, nên cần matcher mới hoặc trần theo ngày trước khi bật.
- Nghiệm thu: bật công tắc thì thẻ hiện câu thân thiện; tắt, lỗi hay vi phạm kiểm đầu ra thì hiện câu mẫu (IT với LLM giả trả về con số bịa).

### S8. Đo offline và báo cáo
- Bộ đo: hit-rate@K "giấu lần mua / lần dùng cuối", so sánh xếp hạng luật hiện tại với luật + đồng xuất hiện. Nói thẳng trong báo cáo: kết quả trên dữ liệu giả lập không chứng minh chất lượng thật (vòng tròn).
- Cập nhật `docs/bao-cao/06-phan-he-ai.md`, sơ đồ, và ma trận G2-AI (sheet "G2-AI Phân hệ AI": UC92 = TC-AI-14…17, UC94 = TC-AI-30…35; thêm ca cho dị ứng, nhắc, ẩn, LLM).

## 6. Việc chung mọi lát phải chạm (kiểm trước khi coi là xong)

- **Spec & BR:** BR-AI-18…23 chỉ định nghĩa ở `docs/07` §4.4 (không phải `02`); công thức ở BR-AI-21 (07:140). BR mới từ BR-AI-36. Bảng chỉ mục `docs/02:291` ("BR-AI-01…28") và `docs/INDEX.md:67` đã cũ.
- **ADR:** từ 0165, mỗi quyết định đảo ngược một ADR riêng, ghi rõ thay thế phần nào của ADR-0133. Điểm 11 giả định của ADR-0133 bị chạm phải được đánh dấu.
- **Flyway:** từ V69 (V49 giữ riêng cho BE-2; trigger khóa bệnh án V65 chưa vào repo, sẽ lấy số trống kế tiếp; `outOfOrder` tắt).
- **Hợp đồng:** sửa `docs/api/generator/m_ai.py` (không sửa tay yaml), rồi `python docs/api/generator/generate.py ai && node docs/api/check-contracts.mjs`; cập nhật DTO BE + type FE + mock FE.
- **Số ghim:** `OpenApiContractParityIT:146` ghim 248 operation (+1 mỗi endpoint mới, kèm dòng chú thích 144–145); `ConfigKey` 85 khóa; `SchemaMigrationIT.ERD_TABLES` 81 bảng (+1 mỗi bảng mới).
- **Hợp đồng chéo:** mỗi method mới ngoài `ai` thêm hàng vào `docs/06` §6b (#27…), mục I-13… ở `docs/07` §11, và bảng §6 nếu có hạn giao.
- **Test hiện có sẽ đổi:** `RecommendationServiceTest` (37), `RecoAttributesTest` (11), `RecommendationIT`, `ItemProfileIT`, `RecommendPage.test.tsx`, `ai.mock.test.ts`; quy ước dự án: đột biến lên mỗi bộ lọc / công thức.

## 7. Chạm module của người khác (cần xác nhận trước khi thiết kế chi tiết S2, S3, S5, S6)

| Lát | Cần | Module / chủ | Dạng thay đổi |
|---|---|---|---|
| S2 | Đọc `follow_up_date` sắp tới theo thú | visit / BE-1 | method mới trên `VisitQueryApi` (hoặc `FollowUpApi`) |
| S3 | Bảng `pet_allergies` + endpoint khai báo + `PetQueryApi` trả dị ứng | customer / BE-2 | migration, API, form FE chủ thú |
| S5 | Đọc lịch sử cân nặng; cột BCS trên `weight_records`; ô BCS khi bác sĩ ghi cân | customer / BE-2, visit / BE-1, FE panel bác sĩ | method đọc, migration, DTO `RecordWeightRequest` |
| S6 | Đọc dòng đơn PAID để tính đồng xuất hiện | sales hoặc shop / BE-2 | method đọc mới |

Hiến từng duyệt sửa module catalog của BE-2 (ADR-0133, `findRecommendDisplay`, ghi ở `docs/06` §6b hàng 16). Mỗi thay đổi ở bảng trên cần đúng cách: duyệt rõ ràng, ghi `docs/06` §6b, báo chủ module.

## 8. Câu hỏi mở (chỉ Hiến trả lời được; ảnh hưởng thứ được xây)

1. **Quyền sở hữu:** Hiến có duyệt tự sửa các module ở §7 (như lần `findRecommendDisplay`) hay muốn giao BE-1 / BE-2 làm và `ai` chỉ gọi qua interface? (Quyết định kế hoạch của S2, S3, S5, S6.)
2. **Dị ứng:** ai được khai / sửa (chủ thú; bác sĩ; lễ tân)? Mình đề xuất chủ thú + bác sĩ.
3. **Nhật ký phản hồi:** lưu bao lâu? Mình đề xuất 12 tháng ([CFG]) rồi xóa; có cần chủ thú đồng ý?
4. **BCS:** có bật ô BCS cho bác sĩ không? Nếu không thì bỏ phần BCS ở S5 và chỉ giữ câu cân nặng mềm.

## 9. Rủi ro

- Dữ liệu demo giả lập có thể làm kết quả đo offline trông tốt vì bị vòng tròn (do người viết kịch bản chọn).
- Quota / giá LLM; công tắc S7 tắt mặc định để bật có chủ ý sau khi đo.
- Dị ứng chưa khai báo sẽ bị hiểu nhầm là an toàn: UI luôn nói "chưa có dị ứng nào được khai báo".
- Cache theo tiến trình: nếu chạy nhiều instance, ghi từ instance khác chỉ có hiệu lực qua khóa `trace()`, không qua xóa cache.
- Spec trôi: `docs/02:291`, `docs/INDEX.md:67`, `m_ai.py:5` đã cũ so với `07` (BR-AI-35); sửa cùng lúc để khỏi đẻ thêm lệch.

## 10. Để lại cho người cài đặt

Tên bảng, cột, nhãn dị nguyên cụ thể; câu mẫu lý do và nhắc; điểm số của thành phần đồng xuất hiện và trọng số ban đầu; thiết kế chi tiết từng lát (viết một đoạn đặc tả ngắn ở đầu mỗi lát trước khi làm); chi tiết trang FE (vị trí thẻ nhắc, nút "Không phù hợp", đích dẫn CTA đặt lịch: hiện CTA GROOMING tới `/booking` không truyền `itemId`).

## 11. Quyết định của tác giả (chốt sau builder check; Hiến sửa được)

Các điểm dưới đây người lập kế hoạch có thể đoán sai, nên mình chốt sẵn. Không phải điều Hiến đã duyệt.

1. **S3, sản phẩm chưa có hồ sơ item:** với thú có ≥ 1 dị ứng, một sản phẩm chỉ được hiện khi hồ sơ item của nó *nêu rõ* "không phải đồ ăn" hoặc đã xác minh thành phần và không chứa nhãn dị nguyên. Chưa có hồ sơ thì bị ẩn và tính vào `safetyNotes[]`. Hệ quả cố ý: danh sách PRODUCT của thú dị ứng gần như rỗng cho tới khi UC94 nhập xong 30–50 sản phẩm. Không dựa vào `categoryId` của catalog để đoán "là đồ ăn" (chưa kiểm độ tin cậy). Cột mặc định ở V69 theo hướng "chưa biết", không backfill.
2. **S5 tách làm hai để quyết định muộn được:** S5a = đọc chuỗi cân (BE-2) + câu cân nặng mềm; S5b = BCS (3 chủ). Hiến không bật BCS thì chỉ làm S5a.
3. **S7, lần tải đầu chưa có cache:** gọi LLM đồng bộ với timeout riêng ngắn ([CFG], đề xuất 5 giây), quá hạn thì trả câu mẫu ngay và không retry. Không làm cách "trả mẫu trước, nâng cấp sau" vì thêm phạm vi hợp đồng + FE + đổi thiết kế cache. `explanation` chỉ áp cho `items`; `reminders` và `safetyNotes` luôn dùng câu mẫu, vì là nội dung an toàn / lịch.
4. **S4:** chỉ số "tỉ lệ click theo nhóm" là truy vấn SQL ghi trong báo cáo, không thêm endpoint admin. SHOWN khử trùng lặp theo (thú, mục, ngày) để mẫu số không phình theo số lần tải trang. Mặc định lưu 12 tháng, không thêm công tắc đồng ý trong UI (nếu Hiến muốn có đồng ý thì §8 câu 3 đổi phạm vi).
5. **S2, tái khám:** áp đúng điều kiện hủy của BR-TB-06 (đã có lịch BOOKED nhóm Khám / Tiêm, đã có Visit khám mới, hoặc thú đã mất thì không hiện thẻ). Thẻ chỉ hiện trong khoảng "từ N ngày trước hạn tới ngày hạn", không có thẻ quá hạn (BR-TB-06 ghi "Không có nhắc quá hạn"); `follow_up_reminded_at` (đã gửi email) không làm ẩn thẻ trong ứng dụng.
6. **Nếu Hiến không duyệt sửa module người khác (§8 câu 1):** S0, S1, S4, S7, S8 chỉ nằm trong `ai` nên làm được ngay; S2, S3, S5, S6 thành yêu cầu giao BE-1 / BE-2 qua `docs/06` §6b, `ai` gọi qua interface mới với stub (theo quy tắc placeholder của T55). Đường găng khi đó là thời hạn giao của hai bạn, không phải của `ai`.

## 12. Điều chưa kiểm khi viết

- Chưa đọc trực tiếp ADR-0133 (chỉ qua tóm tắt agent) và chưa chạy bộ test nào.
- Số dòng / số lượng test lấy từ `ls` và `grep` ngày 2/12 trên cây làm việc local, không phải `origin/dev`.
- Số dòng thật của `ai_item_profiles` trên DB sống 5433 chưa kiểm (nhiều khả năng rỗng); lát S1 / S3 / S6 đều cần UC94 nhập hồ sơ cho 30–50 sản phẩm để thấy tác dụng (đã có yêu cầu ở `07` §7.2).
