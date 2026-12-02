# Phiếu điền dữ liệu seed: danh mục, sản phẩm, vaccine, tồn kho

File này để **bạn điền**. Điền xong, báo Claude: "đọc `BE/scripts/seed/input.md`". Claude sẽ kiểm tra, báo lỗi nếu có, rồi sinh script `02-catalog-stock.sql`.

Bạn **không** cần điền nhân viên, chi nhánh, dịch vụ, khách và thú cưng: Claude tự đặt dữ liệu mẫu cho các phần đó (D3, D4, D5, D8).

## Cách điền

- Có 6 bảng, từ **A** đến **F**. Điền theo thứ tự, vì bảng sau dùng lại tên đã điền ở bảng trước.
- Mỗi dòng trong bảng là một bản ghi. Các dòng đang có chỉ là **ví dụ**: bạn sửa, xóa hoặc thêm dòng mới tùy ý.
- Cột có dấu `*` là **bắt buộc**. Cột không có dấu `*` được để trống.
- Cách viết giá trị:
  - **Tiền** (VND): viết số nguyên, không dấu chấm, không chữ "đ". Ví dụ `150000`.
  - **Ngày**: viết dạng `YYYY-MM-DD`. Ví dụ `2027-06-30`.
  - **Cột có / không**: ghi `x` nếu có, để trống nếu không.
  - Trong ô **không được có ký tự `|`**, vì nó phá vỡ bảng.
- Giữ nguyên dòng tiêu đề và dòng `|---|` của mỗi bảng.

---

## A. Danh mục sản phẩm

Đây là các nhóm hiển thị ở cửa hàng và màn quản lý sản phẩm.

| Cột | Điền gì |
|---|---|
| Tên danh mục* | Tên nhóm sản phẩm. Không được trùng với danh mục khác. |

| Tên danh mục* |
|---|
| Thức ăn |
| Phụ kiện |
| Vệ sinh – chăm sóc |
| Thuốc |
| Vaccine |

---

## B. Loại vaccine

Hệ thống đếm mũi tiêm theo **loại vaccine**, không theo nhãn hàng. Ví dụ: hai nhãn vaccine dại khác nhau vẫn cùng một loại "Dại".

| Cột | Điền gì |
|---|---|
| Tên loại vaccine* | Tên bệnh mà vaccine phòng. |
| Loài* | `DOG` (chó), `CAT` (mèo) hoặc `OTHER` (loài khác). |

Không được có hai dòng trùng cả tên lẫn loài. "Dại / DOG" và "Dại / CAT" là hai loại khác nhau, nên được phép.

| Tên loại vaccine* | Loài* |
|---|---|
| 7 bệnh (chó) | DOG |
| Dại | DOG |
| 4 bệnh (mèo) | CAT |
| Dại | CAT |

---

## C. Phác đồ tiêm

Phác đồ quy định lịch tiêm cho từng loại vaccine (BR-SP-02). Hệ thống dùng nó để gợi ý mũi tiếp theo, nhắc tái chủng và kiểm tra điều kiện gửi lưu trú.

| Cột | Điền gì |
|---|---|
| Loài* | `DOG`, `CAT` hoặc `OTHER`. Phải khớp với loài của loại vaccine. |
| Loại vaccine* | Tên đã điền ở bảng B. |
| Mũi thứ* | Số thứ tự của mũi: 1, 2, 3… |
| Khoảng cách tới mũi sau (ngày)* | Số ngày từ mũi này tới mũi kế tiếp, phải lớn hơn 0. Mũi nhắc hằng năm thì ghi `365`. |
| Tuổi tối thiểu (tuần)* | Thú phải đủ số tuần tuổi này mới được tiêm mũi đó. |
| Bắt buộc lưu trú | Ghi `x` nếu thú phải tiêm mũi này rồi mới được gửi lưu trú (BR-LT-05). |

Không được trùng bộ (loài + loại vaccine + mũi thứ).

| Loài* | Loại vaccine* | Mũi thứ* | Khoảng cách tới mũi sau (ngày)* | Tuổi tối thiểu (tuần)* | Bắt buộc lưu trú |
|---|---|---|---|---|---|
| DOG | 7 bệnh (chó) | 1 | 21 | 6 | |
| DOG | 7 bệnh (chó) | 2 | 365 | 9 | x |
| DOG | Dại | 1 | 365 | 12 | x |
| CAT | 4 bệnh (mèo) | 1 | 21 | 8 | |
| CAT | 4 bệnh (mèo) | 2 | 365 | 11 | x |
| CAT | Dại | 1 | 365 | 12 | x |

---

## D. Sản phẩm

| Cột | Điền gì |
|---|---|
| SKU* | Mã sản phẩm, **không trùng**. Nên viết chữ in hoa, không dấu, ngăn cách bằng `-`. Ví dụ `TA-RC-MINI-2KG`. |
| Tên* | Tên hiển thị của sản phẩm. |
| Danh mục* | Tên đã điền ở bảng A. |
| Loại* | `GOODS` (hàng hóa: thức ăn, phụ kiện…), `DRUG` (thuốc) hoặc `VACCINE`. |
| Kê đơn | **Chỉ dùng cho Loại `DRUG`** (DB từ chối cờ này ở `GOODS` / `VACCINE`). Ghi `x` nếu là thuốc kê đơn. Thuốc kê đơn **không hiện ở cửa hàng, không bán lẻ, không bán online**; chỉ vào hóa đơn khi bác sĩ kê (BR-SP-01). |
| Hạn dùng | Ghi `x` nếu sản phẩm quản lý theo lô và hạn dùng. **Bắt buộc `x` với thuốc kê đơn và mọi vaccine** (BR-SP-05). |
| Loại vaccine | Chỉ điền khi Loại là `VACCINE`: ghi tên loại ở bảng B. Nếu tên đó có ở nhiều loài thì thêm loài trong ngoặc, ví dụ `Dại (DOG)`. |
| Đơn vị* | Đơn vị bán: `túi`, `hộp`, `chai`, `cái`, `viên`, `liều`… |
| Giá bán* | Giá bán lẻ (VND), lớn hơn 0. |
| Mô tả | Mô tả ngắn, hiển thị ở trang sản phẩm. |
| Link ảnh | URL ảnh (`https://…`) hoặc đường dẫn trong FE (`/products/…`). Để trống thì sản phẩm không có ảnh. |

Chỉ sản phẩm loại `GOODS` được cho vào giỏ hàng online (BR-BH-07).

| SKU* | Tên* | Danh mục* | Loại* | Kê đơn | Hạn dùng | Loại vaccine | Đơn vị* | Giá bán* | Mô tả | Link ảnh |
|---|---|---|---|---|---|---|---|---|---|---|
| TA-RC-MINI-2KG | Royal Canin Mini Adult 2kg | Thức ăn | GOODS | | | | túi | 420000 | Thức ăn hạt cho chó nhỏ trưởng thành | https://res.cloudinary.com/djuq2enmy/image/upload/v1796140985/royal_canni_vy2s1u.jpg|
| PK-VC-DA-M | Vòng cổ da size M | Phụ kiện | GOODS | | | | cái | 120000 | | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/vong-co-cho-meo-con-kitty-cat-zichen-cutepets-acb3ac34-1bd0-481a-bb05-7b0aa06b7e94_tgzxwp.webp|
| VS-SUATAM-500 | Sữa tắm thú cưng 500ml | Vệ sinh – chăm sóc | GOODS | | | | chai | 150000 | |https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/sua_tam_thu_cung_bshfdb.jpg |
| TH-AMOX-250 | Amoxicillin 250mg | Thuốc | DRUG | x | x | | viên | 5000 | Kháng sinh | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/amoxin_cjfptq.webp|
| TH-NEXGARD-M | NexGard chó 4–10kg | Thuốc | DRUG | | x | | viên | 180000 | Trị ve rận | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139826/nex_gard_dog_jaigt7.jpg|
| VC-DHPPI | Vaccine 7 bệnh chó | Vaccine | VACCINE | | x | 7 bệnh (chó) | liều | 250000 | |https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/vaccine_7_benh_cue1rf.webp |
| VC-RAB-DOG | Vaccine Dại chó | Vaccine | VACCINE | | x | Dại (DOG) | liều | 120000 | | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139826/vaccine_dai_cho_uk6cbs.png|

---

## E. Tồn kho ban đầu

Mỗi chi nhánh sẽ có **một phiếu nhập đã xác nhận**, gồm các dòng của chi nhánh đó trong bảng này. Script tạo đầy đủ lô và lịch sử nhập kho giống như khi bạn nhập kho trên giao diện.

| Cột | Điền gì |
|---|---|
| Chi nhánh* | `Cầu Giấy` hoặc `Hai Bà Trưng`. |
| SKU* | SKU đã điền ở bảng D. |
| Số lượng* | Số lượng nhập, lớn hơn 0. |
| Giá nhập* | Giá vốn của một đơn vị (VND), từ 0 trở lên. |
| Số lô | **Bắt buộc** nếu sản phẩm có `x` ở cột Hạn dùng (bảng D). Sản phẩm không quản lý hạn dùng thì **để trống**. |
| Hạn dùng | Đi kèm Số lô: **bắt buộc** khi sản phẩm có `x` ở cột Hạn dùng và phải **sau ngày nhập** (ngày chạy script). Sản phẩm không quản lý hạn dùng thì **để trống**. |
| Tồn tối thiểu | Ngưỡng cảnh báo tồn thấp của sản phẩm tại chi nhánh đó (ST08). Để trống nghĩa là không cảnh báo. |

Lưu ý khi điền:
- Một SKU có nhiều lô thì mỗi lô viết một dòng.
- Sản phẩm không có dòng nào ở bảng này sẽ có tồn bằng 0 và không bán được.
- Muốn demo cảnh báo thì thêm một lô có hạn dùng gần (vài tuần tới), hoặc điền số lượng thấp hơn Tồn tối thiểu.

| Chi nhánh* | SKU* | Số lượng* | Giá nhập* | Số lô | Hạn dùng | Tồn tối thiểu |
|---|---|---|---|---|---|---|
| Cầu Giấy | TA-RC-MINI-2KG | 20 | 330000 | | | 5 |
| Cầu Giấy | TH-AMOX-250 | 200 | 2500 | AMX2612 | 2027-12-31 | 50 |
| Cầu Giấy | VC-DHPPI | 30 | 150000 | DHP2611 | 2027-06-30 | 10 |
| Hai Bà Trưng | TA-RC-MINI-2KG | 15 | 330000 | | | 5 |
| Hai Bà Trưng | VC-RAB-DOG | 25 | 70000 | RAB2612 | 2026-12-20 | 10 |

---

## F. Nhà cung cấp

Các phiếu nhập ở bảng E lấy hàng từ nhà cung cấp trong bảng này.

| Cột | Điền gì |
|---|---|
| Tên* | Tên nhà cung cấp, không trùng. |
| SĐT* | Số điện thoại. |
| Địa chỉ | Địa chỉ, có thể để trống. |
| Dùng cho chi nhánh | `Cầu Giấy` hoặc `Hai Bà Trưng`: phiếu nhập của chi nhánh đó ghi nhà cung cấp này. Để trống thì dòng đầu tiên trong bảng được dùng cho mọi chi nhánh. |

| Tên* | SĐT* | Địa chỉ | Dùng cho chi nhánh |
|---|---|---|---|
| Công ty TNHH Thú Y Việt | 0243 123 4567 | Cầu Giấy, Hà Nội | Cầu Giấy |
| Phân phối Pet Food Hà Nội | 0243 765 4321 | Hai Bà Trưng, Hà Nội | Hai Bà Trưng |

---

## Ghi chú thêm cho Claude (không bắt buộc)

Ghi bất cứ yêu cầu nào khác ở đây, ví dụ: "sinh thêm 10 sản phẩm thức ăn giống mẫu", "lấy ảnh từ `FE/public/products/`".

-
