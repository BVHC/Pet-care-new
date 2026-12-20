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
| Bánh thưởng & snack |
| Phụ kiện |
| Đồ chơi |
| Vệ sinh – chăm sóc |
| Ổ nằm & vận chuyển |
| Thực phẩm chức năng |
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
| Id* | Id cố định của sản phẩm, **không trùng**, lấy theo DB demo (`BE/scripts/demo-db`): `03-ai-reco-enrichment.sql` tham chiếu sản phẩm theo id. Sản phẩm mới thì lấy số lớn hơn mọi id đang có. |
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

| Id* | SKU* | Tên* | Danh mục* | Loại* | Kê đơn | Hạn dùng | Loại vaccine | Đơn vị* | Giá bán* | Mô tả | Link ảnh |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | TA-RC-MINI-2KG | Royal Canin Mini Adult 2kg | Thức ăn | GOODS |  |  |  | túi | 420000 | Thức ăn hạt cho chó nhỏ trưởng thành | https://res.cloudinary.com/djuq2enmy/image/upload/v1796140985/royal_canni_vy2s1u.jpg |
| 2 | WK-PATE-85 | Pate Whiskas 85g | Thức ăn | GOODS |  |  |  | gói | 18000 |  | /products/wk-pate-85.jpg |
| 3 | VONG-CO-S | Vòng cổ size S | Phụ kiện | GOODS |  |  |  | cái | 65000 |  | /products/vong-co-s.jpg |
| 4 | TH-AMOX-250 | Amoxicillin 250mg | Thuốc | DRUG | x | x |  | viên | 5000 | Kháng sinh | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/amoxin_cjfptq.webp |
| 5 | VITA-PET | Vitamin tổng hợp PetCare (60 viên) | Thuốc | DRUG |  | x |  | lọ | 120000 |  | /products/vita-pet.jpg |
| 6 | VC-RAB-DOG | Vaccine Dại chó | Vaccine | VACCINE |  | x | Dại (DOG) | liều | 120000 |  | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139826/vaccine_dai_cho_uk6cbs.png |
| 7 | VC-DHPPI | Vaccine 7 bệnh chó | Vaccine | VACCINE |  | x | 7 bệnh (chó) | liều | 250000 |  | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/vaccine_7_benh_cue1rf.webp |
| 8 | VAC-FEL4 | Vaccine 4 bệnh mèo Felocell 4 | Vaccine | VACCINE |  | x | 4 bệnh (mèo) | liều | 220000 |  |  |
| 9 | RC-MINI-PUPPY-2KG | Hạt Royal Canin Mini Puppy 2kg | Thức ăn | GOODS |  | x |  | túi | 520000 |  | /products/rc-mini-puppy-2kg.jpg |
| 10 | RC-MEDIUM-ADULT-4KG | Hạt Royal Canin Medium Adult 4kg | Thức ăn | GOODS |  | x |  | túi | 780000 |  | /products/rc-medium-adult-4kg.jpg |
| 12 | RC-POODLE-ADULT-500G | Hạt Royal Canin Poodle Adult 500g | Thức ăn | GOODS |  | x |  | túi | 165000 |  | /products/rc-poodle-adult-500g.jpg |
| 13 | RC-GOLDEN-ADULT-3KG | Hạt Royal Canin Golden Retriever Adult 3kg | Thức ăn | GOODS |  | x |  | túi | 890000 |  | /products/rc-golden-adult-3kg.jpg |
| 15 | PED-ADULT-BEEF-1.5KG | Hạt Pedigree Adult vị bò nướng 1.5kg | Thức ăn | GOODS |  | x |  | túi | 125000 |  | /products/ped-adult-beef-1.5kg.jpg |
| 16 | PED-PUPPY-CHICKEN-1.5KG | Hạt Pedigree Puppy vị gà và sữa 1.5kg | Thức ăn | GOODS |  | x |  | túi | 135000 |  | /products/ped-puppy-chicken-1.5kg.jpg |
| 19 | PED-POUCH-CHICKEN-130G | Pate Pedigree vị gà 130g | Thức ăn | GOODS |  | x |  | gói | 18000 |  | /products/ped-pouch-chicken-130g.jpg |
| 21 | SH-PUPPY-3KG | Hạt SmartHeart Puppy 3kg | Thức ăn | GOODS |  | x |  | túi | 295000 |  | /products/sh-puppy-3kg.jpg |
| 23 | MG-MINI-ADULT-800G | Hạt Monge Mini Adult 800g | Thức ăn | GOODS |  | x |  | túi | 195000 |  | /products/mg-mini-adult-800g.jpg |
| 27 | ANF-ORGANIC-PUPPY-2KG | Hạt ANF Organic Puppy 2kg | Thức ăn | GOODS |  | x |  | túi | 740000 |  | /products/anf-organic-puppy-2kg.jpg |
| 29 | RC-INDOOR-CAT-2KG | Hạt Royal Canin Indoor Adult mèo 2kg | Thức ăn | GOODS |  | x |  | túi | 560000 |  | /products/rc-indoor-cat-2kg.jpg |
| 30 | RC-KITTEN-2KG | Hạt Royal Canin Kitten 2kg | Thức ăn | GOODS |  | x |  | túi | 590000 |  | /products/rc-kitten-2kg.jpg |
| 31 | RC-STERILISED-2KG | Hạt Royal Canin Sterilised mèo triệt sản 2kg | Thức ăn | GOODS |  | x |  | túi | 610000 |  | /products/rc-sterilised-2kg.jpg |
| 32 | RC-PERSIAN-2KG | Hạt Royal Canin Persian mèo Ba Tư 2kg | Thức ăn | GOODS |  | x |  | túi | 620000 |  | /products/rc-persian-2kg.jpg |
| 33 | WK-ADULT-TUNA-1.2KG | Hạt Whiskas Adult vị cá ngừ 1.2kg | Thức ăn | GOODS |  | x |  | túi | 95000 |  | /products/wk-adult-tuna-1.2kg.jpg |
| 35 | WK-KITTEN-1.1KG | Hạt Whiskas Kitten vị cá biển 1.1kg | Thức ăn | GOODS |  | x |  | túi | 98000 |  | /products/wk-kitten-1.1kg.jpg |
| 36 | WK-PATE-SALMON-85 | Pate Whiskas vị cá hồi 85g | Thức ăn | GOODS |  | x |  | gói | 18000 |  | /products/wk-pate-salmon-85.jpg |
| 37 | WK-PATE-TUNA-85 | Pate Whiskas vị cá ngừ 85g | Thức ăn | GOODS |  | x |  | gói | 18000 |  | /products/wk-pate-tuna-85.jpg |
| 38 | MEO-TUNA-1.2KG | Hạt Me-O Adult vị cá ngừ 1.2kg | Thức ăn | GOODS |  | x |  | túi | 92000 |  | /products/meo-tuna-1.2kg.jpg |
| 39 | MEO-KITTEN-1.1KG | Hạt Me-O Kitten vị cá thu 1.1kg | Thức ăn | GOODS |  | x |  | túi | 99000 |  | /products/meo-kitten-1.1kg.jpg |
| 40 | MEO-GOLD-INDOOR-1.2KG | Hạt Me-O Gold Indoor 1.2kg | Thức ăn | GOODS |  | x |  | túi | 125000 |  | /products/meo-gold-indoor-1.2kg.jpg |
| 44 | KC-ADULT-SEAFOOD-1.4KG | Hạt KitCat Adult vị hải sản 1.4kg | Thức ăn | GOODS |  | x |  | túi | 85000 |  | /products/kc-adult-seafood-1.4kg.jpg |
| 46 | RC-FIT32-2KG | Hạt Royal Canin Fit 32 mèo 2kg | Thức ăn | GOODS |  | x |  | túi | 585000 |  | /products/rc-fit32-2kg.jpg |
| 47 | PED-DENTASTIX-S | Xương chải răng Pedigree Dentastix size S (7 que) | Bánh thưởng & snack | GOODS |  | x |  | gói | 78000 |  | /products/ped-dentastix-s.jpg |
| 48 | PED-DENTASTIX-M | Xương chải răng Pedigree Dentastix size M (7 que) | Bánh thưởng & snack | GOODS |  | x |  | gói | 98000 |  | /products/ped-dentastix-m.jpg |
| 51 | MEO-CREAMY-TUNA-4X15G | Súp thưởng Me-O Creamy vị cá ngừ (4 tuýp) | Bánh thưởng & snack | GOODS |  | x |  | gói | 36000 |  | /products/meo-creamy-tuna-4x15g.jpg |
| 52 | SNK-JERKY-CHICKEN-100G | Thịt gà sấy khô cho chó mèo 100g | Bánh thưởng & snack | GOODS |  | x |  | gói | 55000 |  | /products/snk-jerky-chicken-100g.jpg |
| 53 | SNK-JERKY-BEEF-100G | Thịt bò sấy khô cho chó 100g | Bánh thưởng & snack | GOODS |  | x |  | gói | 68000 |  | /products/snk-jerky-beef-100g.jpg |
| 54 | SNK-BONE-S | Xương gặm da bò size S | Bánh thưởng & snack | GOODS |  | x |  | cái | 25000 |  | /products/snk-bone-s.jpg |
| 58 | SNK-CATNIP-BISCUIT | Bánh quy catnip cho mèo 50g | Bánh thưởng & snack | GOODS |  | x |  | gói | 34000 |  | /products/snk-catnip-biscuit.jpg |
| 59 | TOY-BALL-RUBBER-S | Bóng cao su có chuông size S | Đồ chơi | GOODS |  |  |  | cái | 25000 |  | /products/toy-ball-rubber-s.jpg |
| 61 | TOY-ROPE-KNOT | Dây thừng cắn gặm 3 nút | Đồ chơi | GOODS |  |  |  | cái | 45000 |  | /products/toy-rope-knot.jpg |
| 64 | TOY-FRISBEE-RUBBER | Đĩa bay cao su cho chó | Đồ chơi | GOODS |  |  |  | cái | 68000 |  | /products/toy-frisbee-rubber.jpg |
| 65 | TOY-CAT-WAND | Cần câu mèo gắn lông vũ | Đồ chơi | GOODS |  |  |  | cái | 49000 |  | /products/toy-cat-wand.jpg |
| 67 | TOY-CAT-TUNNEL | Đường hầm chơi gấp gọn cho mèo | Đồ chơi | GOODS |  |  |  | cái | 165000 |  | /products/toy-cat-tunnel.jpg |
| 69 | TOY-SCRATCH-BOARD | Bàn cào móng mèo bằng carton | Đồ chơi | GOODS |  |  |  | cái | 79000 |  | /products/toy-scratch-board.jpg |
| 70 | TOY-CAT-LASER | Đèn chiếu điểm sáng chơi với mèo | Đồ chơi | GOODS |  |  |  | cái | 59000 |  | /products/toy-cat-laser.jpg |
| 71 | VS-SUATAM-500 | Sữa tắm thú cưng 500ml | Vệ sinh – chăm sóc | GOODS |  |  |  | chai | 150000 |  | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/sua_tam_thu_cung_bshfdb.jpg |
| 72 | SH-CAT-SENSITIVE-250 | Sữa tắm mèo cho da nhạy cảm 250ml | Vệ sinh – chăm sóc | GOODS |  |  |  | chai | 118000 |  | /products/sh-cat-sensitive-250.jpg |
| 73 | SH-ANTITICK-250 | Sữa tắm hỗ trợ trị ve rận 250ml | Vệ sinh – chăm sóc | GOODS |  |  |  | chai | 145000 |  | /products/sh-antitick-250.jpg |
| 75 | WIPE-80 | Khăn ướt vệ sinh thú cưng (80 tờ) | Vệ sinh – chăm sóc | GOODS |  |  |  | gói | 62000 |  | /imgs/V_E1_BB_87_20sinh_1770000849817_400x400.jpg |
| 76 | EAR-CLEAN-60 | Dung dịch vệ sinh tai 60ml | Vệ sinh – chăm sóc | GOODS |  |  |  | chai | 85000 |  | /products/ear-clean-60.jpg |
| 77 | EYE-CLEAN-50 | Nước vệ sinh mắt 50ml | Vệ sinh – chăm sóc | GOODS |  |  |  | chai | 79000 |  | /imgs/V_E1_BB_87_20sinh_1770000849817_400x400.jpg |
| 78 | TOOTH-KIT | Bộ bàn chải và kem đánh răng cho thú cưng | Vệ sinh – chăm sóc | GOODS |  |  |  | bộ | 95000 |  | /imgs/V_E1_BB_87_20sinh_1770000849817_400x400.jpg |
| 80 | LITTER-TOFU-6L | Cát đậu nành vệ sinh cho mèo 6L | Vệ sinh – chăm sóc | GOODS |  |  |  | túi | 135000 |  | /products/litter-tofu-6l.jpg |
| 81 | LITTER-BENTONITE-10L | Cát vón bentonite 10L | Vệ sinh – chăm sóc | GOODS |  |  |  | túi | 150000 |  | /products/litter-bentonite-10l.jpg |
| 83 | POOP-BAG-ROLL | Túi nhặt phân (hộp 10 cuộn) | Vệ sinh – chăm sóc | GOODS |  |  |  | hộp | 39000 |  | /products/poop-bag-roll.jpg |
| 84 | PAD-TRAIN-50 | Tã lót vệ sinh huấn luyện (50 miếng) | Vệ sinh – chăm sóc | GOODS |  |  |  | gói | 195000 |  | /products/pad-train-50.jpg |
| 85 | BRUSH-SLICKER | Lược chải lông slicker | Vệ sinh – chăm sóc | GOODS |  |  |  | cái | 89000 |  | /products/brush-slicker.jpg |
| 86 | NAIL-CLIPPER | Kìm cắt móng thú cưng | Vệ sinh – chăm sóc | GOODS |  |  |  | cái | 69000 |  | /products/nail-clipper.jpg |
| 87 | PK-VC-DA-M | Vòng cổ da size M | Phụ kiện | GOODS |  |  |  | cái | 120000 |  | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139825/vong-co-cho-meo-con-kitty-cat-zichen-cutepets-acb3ac34-1bd0-481a-bb05-7b0aa06b7e94_tgzxwp.webp |
| 88 | VONG-CO-L | Vòng cổ size L | Phụ kiện | GOODS |  |  |  | cái | 85000 |  | /products/vong-co-l.jpg |
| 89 | DAY-DAT-M | Dây dắt có đệm tay size M | Phụ kiện | GOODS |  |  |  | cái | 95000 |  | /products/day-dat-m.jpg |
| 90 | YEM-NGUC-S | Yếm ngực size S | Phụ kiện | GOODS |  |  |  | cái | 110000 |  | /products/yem-nguc-s.jpg |
| 91 | YEM-NGUC-M | Yếm ngực size M | Phụ kiện | GOODS |  |  |  | cái | 125000 |  | /products/yem-nguc-m.jpg |
| 93 | BAT-AN-DOI | Bát đôi ăn uống kèm chân đế | Phụ kiện | GOODS |  |  |  | cái | 89000 |  | /products/bat-an-doi.jpg |
| 95 | AO-THUN-S | Áo thun cho chó size S | Phụ kiện | GOODS |  |  |  | cái | 85000 |  | /products/ao-thun-s.jpg |
| 96 | AO-LEN-MEO | Áo len cho mèo | Phụ kiện | GOODS |  |  |  | cái | 89000 |  | /products/ao-len-meo.jpg |
| 98 | THE-TEN-KHAC | Thẻ tên thú cưng khắc tên | Phụ kiện | GOODS |  |  |  | cái | 35000 |  | /products/the-ten-khac.jpg |
| 99 | RO-MOM-M | Rọ mõm cho chó size M | Phụ kiện | GOODS |  |  |  | cái | 55000 |  | /products/ro-mom-m.jpg |
| 100 | OM-NEM-M | Nệm ngủ tròn size M | Ổ nằm & vận chuyển | GOODS |  |  |  | cái | 245000 |  | /products/om-nem-m.jpg |
| 102 | OM-HANG-MEO | Ổ nằm hình hang cho mèo | Ổ nằm & vận chuyển | GOODS |  |  |  | cái | 285000 |  | /products/om-hang-meo.jpg |
| 104 | TUI-VC-TRONGSUOT | Túi vận chuyển mèo trong suốt | Ổ nằm & vận chuyển | GOODS |  |  |  | cái | 320000 |  | /products/tui-vc-trongsuot.jpg |
| 105 | LONG-VC-M | Lồng vận chuyển nhựa size M | Ổ nằm & vận chuyển | GOODS |  |  |  | cái | 410000 |  | /products/long-vc-m.jpg |
| 106 | LONG-VC-L | Lồng vận chuyển nhựa size L | Ổ nằm & vận chuyển | GOODS |  |  |  | cái | 520000 |  | /products/long-vc-l.jpg |
| 107 | BALO-PHI-HANH | Balo phi hành gia vận chuyển thú cưng | Ổ nằm & vận chuyển | GOODS |  |  |  | cái | 380000 |  | /products/balo-phi-hanh.jpg |
| 108 | FS-OMEGA3-60 | Dầu cá Omega-3 cho chó mèo (60 viên) | Thực phẩm chức năng | GOODS |  | x |  | lọ | 185000 |  | /products/fs-omega3-60.jpg |
| 109 | FS-LACTO-30 | Men vi sinh cho chó mèo (30 gói) | Thực phẩm chức năng | GOODS |  | x |  | hộp | 145000 |  | /products/fs-lacto-30.jpg |
| 110 | FS-JOINT-60 | Viên bổ khớp Glucosamine (60 viên) | Thực phẩm chức năng | GOODS |  | x |  | lọ | 235000 |  | /imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg |
| 111 | FS-SKINCOAT-60 | Viên hỗ trợ da và lông (60 viên) | Thực phẩm chức năng | GOODS |  | x |  | lọ | 195000 |  | /products/fs-skincoat-60.jpg |
| 112 | FS-MILK-DOG-400 | Sữa bột cho chó con 400g | Thực phẩm chức năng | GOODS |  | x |  | hộp | 285000 |  | /products/fs-milk-dog-400.jpg |
| 113 | FS-MILK-CAT-300 | Sữa bột cho mèo con 300g | Thực phẩm chức năng | GOODS |  | x |  | hộp | 265000 |  | /products/fs-milk-cat-300.jpg |
| 114 | FS-LYSINE-GEL-60 | Gel Lysine bổ sung cho mèo 60g | Thực phẩm chức năng | GOODS |  | x |  | tuýp | 168000 |  | /imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg |
| 115 | FS-HAIRBALL-GEL-50 | Gel hỗ trợ tiêu búi lông cho mèo 50g | Thực phẩm chức năng | GOODS |  | x |  | tuýp | 155000 |  | /products/fs-hairball-gel-50.jpg |
| 116 | TH-TICK-SPOT-S | Thuốc nhỏ gáy hỗ trợ ve rận size S | Thuốc | DRUG |  | x |  | ống | 165000 |  | /imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg |
| 117 | TH-NEXGARD-M | NexGard chó 4–10kg | Thuốc | DRUG |  | x |  | viên | 180000 | Trị ve rận | https://res.cloudinary.com/djuq2enmy/image/upload/v1796139826/nex_gard_dog_jaigt7.jpg |
| 118 | TH-EYE-DROP-10 | Nước nhỏ mắt thú cưng 10ml | Thuốc | DRUG |  | x |  | lọ | 68000 |  | /products/th-eye-drop-10.jpg |
| 119 | TH-EAR-DROP-20 | Dung dịch nhỏ tai thú cưng 20ml | Thuốc | DRUG |  | x |  | lọ | 95000 |  | /imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg |
| 120 | TH-WOUND-SPRAY-50 | Xịt sát trùng vết thương ngoài da 50ml | Thuốc | DRUG |  | x |  | chai | 79000 |  | /imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg |
| 121 | TH-DEWORM-TAB | Thuốc tẩy giun dạng viên (vỉ 2 viên) | Thuốc | DRUG |  | x |  | vỉ | 45000 |  | /imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg |
| 122 | CEPH-250 | Cefalexin 250mg | Thuốc | DRUG | x | x |  | viên | 12000 | Kháng sinh, chỉ bán theo đơn của bác sĩ. |  |
| 123 | MET-250 | Metronidazole 250mg | Thuốc | DRUG | x | x |  | viên | 6000 | Chỉ bán theo đơn của bác sĩ. | /products/met-250.jpg |
| 124 | PRED-5 | Prednisolone 5mg | Thuốc | DRUG | x | x |  | viên | 4000 | Chỉ bán theo đơn của bác sĩ. | /products/pred-5.jpg |
| 125 | DOXY-100 | Doxycycline 100mg | Thuốc | DRUG | x | x |  | viên | 9000 | Kháng sinh, chỉ bán theo đơn của bác sĩ. | /products/doxy-100.jpg |
| 126 | ENRO-50 | Enrofloxacin 50mg | Thuốc | DRUG | x | x |  | viên | 10000 | Kháng sinh, chỉ bán theo đơn của bác sĩ. | /products/enro-50.jpg |
| 127 | FURO-20 | Furosemide 20mg | Thuốc | DRUG | x | x |  | viên | 5000 | Chỉ bán theo đơn của bác sĩ. | /products/furo-20.jpg |
| 128 | OMEP-20 | Omeprazole 20mg | Thuốc | DRUG | x | x |  | viên | 7000 | Chỉ bán theo đơn của bác sĩ. | /products/omep-20.jpg |
| 129 | AMOX-CLAV-375 | Amoxicillin + Clavulanate 375mg | Thuốc | DRUG | x | x |  | viên | 15000 | Kháng sinh, chỉ bán theo đơn của bác sĩ. |  |
| 130 | VAC-NOBIVAC-RABIES | Vaccine Dại chó Nobivac Rabies | Vaccine | VACCINE |  | x | Dại (DOG) | liều | 140000 |  | /products/vac-nobivac-rabies.jpg |
| 131 | VAC-RABIES-CAT | Vaccine Dại mèo Rabisin | Vaccine | VACCINE |  | x | Dại (CAT) | liều | 150000 |  | /products/vac-rabies-cat.jpg |
| 132 | VAC-EURICAN-DHPPI | Vaccine 7 bệnh chó Eurican DHPPi2-L | Vaccine | VACCINE |  | x | 7 bệnh (chó) | liều | 195000 |  |  |
| 134 | VAC-PUREVAX-FEL4 | Vaccine 4 bệnh mèo Purevax RCPCh | Vaccine | VACCINE |  | x | 4 bệnh (mèo) | liều | 235000 |  |  |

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
| Cầu Giấy | TA-RC-MINI-2KG | 20 | 330000 |  |  | 5 |
| Cầu Giấy | TH-AMOX-250 | 200 | 2500 | AMX2612 | 2027-12-31 | 50 |
| Cầu Giấy | VC-DHPPI | 30 | 150000 | DHP2611 | 2027-06-30 | 10 |
| Hai Bà Trưng | TA-RC-MINI-2KG | 15 | 330000 |  |  | 5 |
| Hai Bà Trưng | VC-RAB-DOG | 25 | 70000 | RAB2612 | 2026-12-20 | 10 |
| Cầu Giấy | WK-PATE-85 | 6 | 11000 |  |  | 20 |
| Cầu Giấy | VONG-CO-S | 30 | 42000 |  |  | 7 |
| Cầu Giấy | VITA-PET | 30 | 78000 | VITA2712 | 2027-12-31 | 7 |
| Cầu Giấy | VC-RAB-DOG | 30 | 78000 | VC2709 | 2027-09-30 | 7 |
| Cầu Giấy | VAC-FEL4 | 15 | 143000 | VAC2709 | 2027-09-30 | 3 |
| Cầu Giấy | RC-MINI-PUPPY-2KG | 8 | 338000 | RC2803 | 2028-03-31 | 2 |
| Cầu Giấy | RC-MEDIUM-ADULT-4KG | 8 | 507000 | RC2709 | 2027-09-30 | 2 |
| Cầu Giấy | RC-POODLE-ADULT-500G | 15 | 107000 | RC2712 | 2027-12-31 | 3 |
| Cầu Giấy | RC-GOLDEN-ADULT-3KG | 8 | 578000 | RC2803 | 2028-03-31 | 2 |
| Cầu Giấy | PED-ADULT-BEEF-1.5KG | 30 | 81000 | PED2709 | 2027-09-30 | 7 |
| Cầu Giấy | PED-PUPPY-CHICKEN-1.5KG | 30 | 88000 | PED2712 | 2027-12-31 | 7 |
| Cầu Giấy | PED-POUCH-CHICKEN-130G | 120 | 11000 | PED2803 | 2028-03-31 | 30 |
| Cầu Giấy | SH-PUPPY-3KG | 15 | 192000 | SH2709 | 2027-09-30 | 3 |
| Cầu Giấy | MG-MINI-ADULT-800G | 15 | 127000 | MG2712 | 2027-12-31 | 3 |
| Cầu Giấy | ANF-ORGANIC-PUPPY-2KG | 8 | 481000 | ANF2803 | 2028-03-31 | 2 |
| Cầu Giấy | RC-INDOOR-CAT-2KG | 8 | 364000 | RC2709 | 2027-09-30 | 2 |
| Cầu Giấy | RC-KITTEN-2KG | 8 | 384000 | RC2712 | 2027-12-31 | 2 |
| Cầu Giấy | RC-STERILISED-2KG | 8 | 396000 | RC2803 | 2028-03-31 | 2 |
| Cầu Giấy | RC-PERSIAN-2KG | 2 | 403000 | RC2709 | 2027-09-30 | 5 |
| Cầu Giấy | WK-ADULT-TUNA-1.2KG | 30 | 62000 | WK2712 | 2027-12-31 | 7 |
| Cầu Giấy | WK-KITTEN-1.1KG | 30 | 64000 | WK2803 | 2028-03-31 | 7 |
| Cầu Giấy | WK-PATE-SALMON-85 | 120 | 11000 | WK2709 | 2027-09-30 | 30 |
| Cầu Giấy | WK-PATE-TUNA-85 | 120 | 11000 | WK2712 | 2027-12-31 | 30 |
| Cầu Giấy | MEO-TUNA-1.2KG | 30 | 60000 | MEO2803 | 2028-03-31 | 7 |
| Cầu Giấy | MEO-KITTEN-1.1KG | 30 | 64000 | MEO2709 | 2027-09-30 | 7 |
| Cầu Giấy | MEO-GOLD-INDOOR-1.2KG | 30 | 81000 | MEO2712 | 2027-12-31 | 7 |
| Cầu Giấy | KC-ADULT-SEAFOOD-1.4KG | 30 | 55000 | KC2803 | 2028-03-31 | 7 |
| Cầu Giấy | RC-FIT32-2KG | 8 | 380000 | RC2709 | 2027-09-30 | 2 |
| Cầu Giấy | PED-DENTASTIX-S | 30 | 51000 | PED2708 | 2027-08-31 | 7 |
| Cầu Giấy | PED-DENTASTIX-M | 30 | 64000 | PED2706 | 2027-06-30 | 7 |
| Cầu Giấy | MEO-CREAMY-TUNA-4X15G | 50 | 23000 | MEO2708 | 2027-08-31 | 12 |
| Cầu Giấy | SNK-JERKY-CHICKEN-100G | 50 | 36000 | SNK2706 | 2027-06-30 | 12 |
| Cầu Giấy | SNK-JERKY-BEEF-100G | 30 | 44000 | SNK2708 | 2027-08-31 | 7 |
| Cầu Giấy | SNK-BONE-S | 50 | 16000 | SNK2706 | 2027-06-30 | 12 |
| Cầu Giấy | SNK-CATNIP-BISCUIT | 50 | 22000 | SNK2708 | 2027-08-31 | 12 |
| Cầu Giấy | TOY-BALL-RUBBER-S | 50 | 16000 |  |  | 12 |
| Cầu Giấy | TOY-ROPE-KNOT | 50 | 29000 |  |  | 12 |
| Cầu Giấy | TOY-FRISBEE-RUBBER | 30 | 44000 |  |  | 7 |
| Cầu Giấy | TOY-CAT-WAND | 50 | 32000 |  |  | 12 |
| Cầu Giấy | TOY-CAT-TUNNEL | 15 | 107000 |  |  | 3 |
| Cầu Giấy | TOY-SCRATCH-BOARD | 30 | 51000 |  |  | 7 |
| Cầu Giấy | TOY-CAT-LASER | 50 | 38000 |  |  | 12 |
| Cầu Giấy | VS-SUATAM-500 | 15 | 98000 |  |  | 3 |
| Cầu Giấy | SH-CAT-SENSITIVE-250 | 30 | 77000 |  |  | 7 |
| Cầu Giấy | SH-ANTITICK-250 | 30 | 94000 |  |  | 7 |
| Cầu Giấy | WIPE-80 | 30 | 40000 |  |  | 7 |
| Cầu Giấy | EAR-CLEAN-60 | 30 | 55000 |  |  | 7 |
| Cầu Giấy | EYE-CLEAN-50 | 30 | 51000 |  |  | 7 |
| Cầu Giấy | TOOTH-KIT | 30 | 62000 |  |  | 7 |
| Cầu Giấy | LITTER-TOFU-6L | 30 | 88000 |  |  | 7 |
| Cầu Giấy | LITTER-BENTONITE-10L | 15 | 98000 |  |  | 3 |
| Cầu Giấy | POOP-BAG-ROLL | 50 | 25000 |  |  | 12 |
| Cầu Giấy | PAD-TRAIN-50 | 15 | 127000 |  |  | 3 |
| Cầu Giấy | BRUSH-SLICKER | 30 | 58000 |  |  | 7 |
| Cầu Giấy | NAIL-CLIPPER | 30 | 45000 |  |  | 7 |
| Cầu Giấy | PK-VC-DA-M | 30 | 78000 |  |  | 7 |
| Cầu Giấy | VONG-CO-L | 30 | 55000 |  |  | 7 |
| Cầu Giấy | DAY-DAT-M | 30 | 62000 |  |  | 7 |
| Cầu Giấy | YEM-NGUC-S | 30 | 72000 |  |  | 7 |
| Cầu Giấy | YEM-NGUC-M | 30 | 81000 |  |  | 7 |
| Cầu Giấy | BAT-AN-DOI | 30 | 58000 |  |  | 7 |
| Cầu Giấy | AO-THUN-S | 30 | 55000 |  |  | 7 |
| Cầu Giấy | AO-LEN-MEO | 30 | 58000 |  |  | 7 |
| Cầu Giấy | THE-TEN-KHAC | 50 | 23000 |  |  | 12 |
| Cầu Giấy | RO-MOM-M | 50 | 36000 |  |  | 12 |
| Cầu Giấy | OM-NEM-M | 15 | 159000 |  |  | 3 |
| Cầu Giấy | TUI-VC-TRONGSUOT | 15 | 208000 |  |  | 3 |
| Cầu Giấy | LONG-VC-M | 8 | 266000 |  |  | 2 |
| Cầu Giấy | LONG-VC-L | 8 | 338000 |  |  | 2 |
| Cầu Giấy | FS-OMEGA3-60 | 15 | 120000 | FS2710 | 2027-10-31 | 3 |
| Cầu Giấy | FS-LACTO-30 | 6 | 94000 | FS2701 | 2027-01-15 | 7 |
| Cầu Giấy | FS-LACTO-30 | 20 | 94000 | FS2710 | 2027-10-31 | 7 |
| Cầu Giấy | FS-JOINT-60 | 15 | 153000 | FS2710 | 2027-10-31 | 3 |
| Cầu Giấy | FS-SKINCOAT-60 | 15 | 127000 | FS2801 | 2028-01-31 | 3 |
| Cầu Giấy | FS-MILK-DOG-400 | 15 | 185000 | FS2710 | 2027-10-31 | 3 |
| Cầu Giấy | FS-MILK-CAT-300 | 15 | 172000 | FS2801 | 2028-01-31 | 3 |
| Cầu Giấy | FS-LYSINE-GEL-60 | 15 | 109000 | FS2710 | 2027-10-31 | 3 |
| Cầu Giấy | FS-HAIRBALL-GEL-50 | 15 | 101000 | FS2801 | 2028-01-31 | 3 |
| Cầu Giấy | TH-TICK-SPOT-S | 15 | 107000 | TH2712 | 2027-12-31 | 3 |
| Cầu Giấy | TH-NEXGARD-M | 15 | 117000 | TH2806 | 2028-06-30 | 3 |
| Cầu Giấy | TH-EYE-DROP-10 | 30 | 44000 | TH2712 | 2027-12-31 | 7 |
| Cầu Giấy | TH-EAR-DROP-20 | 30 | 62000 | TH2806 | 2028-06-30 | 7 |
| Cầu Giấy | TH-WOUND-SPRAY-50 | 30 | 51000 | TH2712 | 2027-12-31 | 7 |
| Cầu Giấy | TH-DEWORM-TAB | 50 | 29000 | TH2806 | 2028-06-30 | 12 |
| Cầu Giấy | CEPH-250 | 120 | 7000 | CEPH2712 | 2027-12-31 | 30 |
| Cầu Giấy | MET-250 | 120 | 3500 | MET2806 | 2028-06-30 | 30 |
| Cầu Giấy | PRED-5 | 120 | 2500 | PRED2712 | 2027-12-31 | 30 |
| Cầu Giấy | DOXY-100 | 120 | 5500 | DOXY2806 | 2028-06-30 | 30 |
| Cầu Giấy | ENRO-50 | 120 | 6000 | ENRO2712 | 2027-12-31 | 30 |
| Cầu Giấy | FURO-20 | 120 | 3000 | FURO2806 | 2028-06-30 | 30 |
| Cầu Giấy | OMEP-20 | 120 | 4000 | OMEP2712 | 2027-12-31 | 30 |
| Cầu Giấy | AMOX-CLAV-375 | 120 | 9000 | AMOX2806 | 2028-06-30 | 30 |
| Cầu Giấy | VAC-NOBIVAC-RABIES | 30 | 91000 | VAC2706 | 2027-06-30 | 7 |
| Cầu Giấy | VAC-RABIES-CAT | 8 | 98000 | VAC2702 | 2027-02-28 | 3 |
| Cầu Giấy | VAC-RABIES-CAT | 15 | 98000 | VAC2708 | 2027-08-31 | 3 |
| Cầu Giấy | VAC-EURICAN-DHPPI | 15 | 127000 | VAC2706 | 2027-06-30 | 3 |
| Hai Bà Trưng | WK-PATE-85 | 80 | 11000 |  |  | 20 |
| Hai Bà Trưng | VONG-CO-S | 20 | 42000 |  |  | 5 |
| Hai Bà Trưng | TH-AMOX-250 | 80 | 3000 | TH2712 | 2027-12-31 | 20 |
| Hai Bà Trưng | VITA-PET | 20 | 78000 | VITA2806 | 2028-06-30 | 5 |
| Hai Bà Trưng | VC-DHPPI | 10 | 162000 | VC2703 | 2027-03-31 | 2 |
| Hai Bà Trưng | VC-DHPPI | 20 | 162000 | VC2709 | 2027-09-30 | 2 |
| Hai Bà Trưng | VAC-FEL4 | 10 | 143000 | VAC2706 | 2027-06-30 | 2 |
| Hai Bà Trưng | RC-MINI-PUPPY-2KG | 5 | 338000 | RC2709 | 2027-09-30 | 2 |
| Hai Bà Trưng | RC-MEDIUM-ADULT-4KG | 5 | 507000 | RC2712 | 2027-12-31 | 2 |
| Hai Bà Trưng | RC-POODLE-ADULT-500G | 10 | 107000 | RC2803 | 2028-03-31 | 2 |
| Hai Bà Trưng | RC-GOLDEN-ADULT-3KG | 5 | 578000 | RC2709 | 2027-09-30 | 2 |
| Hai Bà Trưng | PED-ADULT-BEEF-1.5KG | 20 | 81000 | PED2712 | 2027-12-31 | 5 |
| Hai Bà Trưng | PED-PUPPY-CHICKEN-1.5KG | 20 | 88000 | PED2803 | 2028-03-31 | 5 |
| Hai Bà Trưng | PED-POUCH-CHICKEN-130G | 80 | 11000 | PED2709 | 2027-09-30 | 20 |
| Hai Bà Trưng | SH-PUPPY-3KG | 10 | 192000 | SH2712 | 2027-12-31 | 2 |
| Hai Bà Trưng | MG-MINI-ADULT-800G | 10 | 127000 | MG2803 | 2028-03-31 | 2 |
| Hai Bà Trưng | ANF-ORGANIC-PUPPY-2KG | 5 | 481000 | ANF2709 | 2027-09-30 | 2 |
| Hai Bà Trưng | RC-INDOOR-CAT-2KG | 5 | 364000 | RC2712 | 2027-12-31 | 2 |
| Hai Bà Trưng | RC-KITTEN-2KG | 5 | 384000 | RC2803 | 2028-03-31 | 2 |
| Hai Bà Trưng | RC-STERILISED-2KG | 5 | 396000 | RC2709 | 2027-09-30 | 2 |
| Hai Bà Trưng | RC-PERSIAN-2KG | 5 | 403000 | RC2712 | 2027-12-31 | 2 |
| Hai Bà Trưng | WK-ADULT-TUNA-1.2KG | 20 | 62000 | WK2803 | 2028-03-31 | 5 |
| Hai Bà Trưng | WK-KITTEN-1.1KG | 20 | 64000 | WK2709 | 2027-09-30 | 5 |
| Hai Bà Trưng | WK-PATE-SALMON-85 | 80 | 11000 | WK2712 | 2027-12-31 | 20 |
| Hai Bà Trưng | WK-PATE-TUNA-85 | 80 | 11000 | WK2803 | 2028-03-31 | 20 |
| Hai Bà Trưng | MEO-TUNA-1.2KG | 20 | 60000 | MEO2709 | 2027-09-30 | 5 |
| Hai Bà Trưng | MEO-KITTEN-1.1KG | 20 | 64000 | MEO2712 | 2027-12-31 | 5 |
| Hai Bà Trưng | MEO-GOLD-INDOOR-1.2KG | 20 | 81000 | MEO2803 | 2028-03-31 | 5 |
| Hai Bà Trưng | KC-ADULT-SEAFOOD-1.4KG | 20 | 55000 | KC2709 | 2027-09-30 | 5 |
| Hai Bà Trưng | RC-FIT32-2KG | 5 | 380000 | RC2712 | 2027-12-31 | 2 |
| Hai Bà Trưng | PED-DENTASTIX-S | 20 | 51000 | PED2706 | 2027-06-30 | 5 |
| Hai Bà Trưng | PED-DENTASTIX-M | 20 | 64000 | PED2708 | 2027-08-31 | 5 |
| Hai Bà Trưng | MEO-CREAMY-TUNA-4X15G | 33 | 23000 | MEO2706 | 2027-06-30 | 8 |
| Hai Bà Trưng | SNK-JERKY-CHICKEN-100G | 33 | 36000 | SNK2708 | 2027-08-31 | 8 |
| Hai Bà Trưng | SNK-JERKY-BEEF-100G | 20 | 44000 | SNK2706 | 2027-06-30 | 5 |
| Hai Bà Trưng | SNK-BONE-S | 33 | 16000 | SNK2708 | 2027-08-31 | 8 |
| Hai Bà Trưng | SNK-CATNIP-BISCUIT | 33 | 22000 | SNK2706 | 2027-06-30 | 8 |
| Hai Bà Trưng | TOY-BALL-RUBBER-S | 33 | 16000 |  |  | 8 |
| Hai Bà Trưng | TOY-ROPE-KNOT | 33 | 29000 |  |  | 8 |
| Hai Bà Trưng | TOY-FRISBEE-RUBBER | 20 | 44000 |  |  | 5 |
| Hai Bà Trưng | TOY-CAT-WAND | 33 | 32000 |  |  | 8 |
| Hai Bà Trưng | TOY-SCRATCH-BOARD | 20 | 51000 |  |  | 5 |
| Hai Bà Trưng | TOY-CAT-LASER | 33 | 38000 |  |  | 8 |
| Hai Bà Trưng | VS-SUATAM-500 | 10 | 98000 |  |  | 2 |
| Hai Bà Trưng | SH-CAT-SENSITIVE-250 | 20 | 77000 |  |  | 5 |
| Hai Bà Trưng | SH-ANTITICK-250 | 20 | 94000 |  |  | 5 |
| Hai Bà Trưng | WIPE-80 | 20 | 40000 |  |  | 5 |
| Hai Bà Trưng | EAR-CLEAN-60 | 20 | 55000 |  |  | 5 |
| Hai Bà Trưng | EYE-CLEAN-50 | 20 | 51000 |  |  | 5 |
| Hai Bà Trưng | TOOTH-KIT | 20 | 62000 |  |  | 5 |
| Hai Bà Trưng | LITTER-TOFU-6L | 4 | 88000 |  |  | 8 |
| Hai Bà Trưng | LITTER-BENTONITE-10L | 10 | 98000 |  |  | 2 |
| Hai Bà Trưng | POOP-BAG-ROLL | 33 | 25000 |  |  | 8 |
| Hai Bà Trưng | PAD-TRAIN-50 | 10 | 127000 |  |  | 2 |
| Hai Bà Trưng | BRUSH-SLICKER | 20 | 58000 |  |  | 5 |
| Hai Bà Trưng | NAIL-CLIPPER | 20 | 45000 |  |  | 5 |
| Hai Bà Trưng | PK-VC-DA-M | 20 | 78000 |  |  | 5 |
| Hai Bà Trưng | VONG-CO-L | 20 | 55000 |  |  | 5 |
| Hai Bà Trưng | DAY-DAT-M | 20 | 62000 |  |  | 5 |
| Hai Bà Trưng | YEM-NGUC-S | 20 | 72000 |  |  | 5 |
| Hai Bà Trưng | YEM-NGUC-M | 20 | 81000 |  |  | 5 |
| Hai Bà Trưng | BAT-AN-DOI | 20 | 58000 |  |  | 5 |
| Hai Bà Trưng | AO-THUN-S | 20 | 55000 |  |  | 5 |
| Hai Bà Trưng | AO-LEN-MEO | 20 | 58000 |  |  | 5 |
| Hai Bà Trưng | THE-TEN-KHAC | 33 | 23000 |  |  | 8 |
| Hai Bà Trưng | RO-MOM-M | 33 | 36000 |  |  | 8 |
| Hai Bà Trưng | OM-NEM-M | 10 | 159000 |  |  | 2 |
| Hai Bà Trưng | TUI-VC-TRONGSUOT | 10 | 208000 |  |  | 2 |
| Hai Bà Trưng | LONG-VC-M | 5 | 266000 |  |  | 2 |
| Hai Bà Trưng | BALO-PHI-HANH | 10 | 247000 |  |  | 2 |
| Hai Bà Trưng | FS-OMEGA3-60 | 10 | 120000 | FS2801 | 2028-01-31 | 2 |
| Hai Bà Trưng | FS-LACTO-30 | 20 | 94000 | FS2710 | 2027-10-31 | 5 |
| Hai Bà Trưng | FS-JOINT-60 | 3 | 153000 | FS2801 | 2028-01-31 | 5 |
| Hai Bà Trưng | FS-SKINCOAT-60 | 10 | 127000 | FS2710 | 2027-10-31 | 2 |
| Hai Bà Trưng | FS-MILK-DOG-400 | 10 | 185000 | FS2801 | 2028-01-31 | 2 |
| Hai Bà Trưng | FS-MILK-CAT-300 | 10 | 172000 | FS2710 | 2027-10-31 | 2 |
| Hai Bà Trưng | FS-LYSINE-GEL-60 | 10 | 109000 | FS2801 | 2028-01-31 | 2 |
| Hai Bà Trưng | FS-HAIRBALL-GEL-50 | 10 | 101000 | FS2710 | 2027-10-31 | 2 |
| Hai Bà Trưng | TH-TICK-SPOT-S | 10 | 107000 | TH2806 | 2028-06-30 | 2 |
| Hai Bà Trưng | TH-NEXGARD-M | 10 | 117000 | TH2712 | 2027-12-31 | 2 |
| Hai Bà Trưng | TH-EYE-DROP-10 | 20 | 44000 | TH2806 | 2028-06-30 | 5 |
| Hai Bà Trưng | TH-EAR-DROP-20 | 20 | 62000 | TH2712 | 2027-12-31 | 5 |
| Hai Bà Trưng | TH-WOUND-SPRAY-50 | 20 | 51000 | TH2806 | 2028-06-30 | 5 |
| Hai Bà Trưng | TH-DEWORM-TAB | 33 | 29000 | TH2712 | 2027-12-31 | 8 |
| Hai Bà Trưng | MET-250 | 100 | 3500 | MET2701 | 2027-01-31 | 20 |
| Hai Bà Trưng | PRED-5 | 80 | 2500 | PRED2806 | 2028-06-30 | 20 |
| Hai Bà Trưng | DOXY-100 | 80 | 5500 | DOXY2712 | 2027-12-31 | 20 |
| Hai Bà Trưng | ENRO-50 | 80 | 6000 | ENRO2806 | 2028-06-30 | 20 |
| Hai Bà Trưng | FURO-20 | 80 | 3000 | FURO2712 | 2027-12-31 | 20 |
| Hai Bà Trưng | OMEP-20 | 80 | 4000 | OMEP2806 | 2028-06-30 | 20 |
| Hai Bà Trưng | AMOX-CLAV-375 | 80 | 9000 | AMOX2712 | 2027-12-31 | 20 |
| Hai Bà Trưng | VAC-NOBIVAC-RABIES | 20 | 91000 | VAC2709 | 2027-09-30 | 5 |
| Hai Bà Trưng | VAC-RABIES-CAT | 10 | 98000 | VAC2706 | 2027-06-30 | 2 |
| Hai Bà Trưng | VAC-EURICAN-DHPPI | 10 | 127000 | VAC2709 | 2027-09-30 | 2 |
| Hai Bà Trưng | VAC-PUREVAX-FEL4 | 10 | 153000 | VAC2706 | 2027-06-30 | 2 |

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
