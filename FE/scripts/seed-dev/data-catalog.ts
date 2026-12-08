// Dữ liệu seed làm giàu catalog + kho (đợt 1, 24/11/2026), dùng bởi cli-catalog.ts. Thương hiệu khớp dải logo ở public/brands (Royal Canin, Pedigree, Whiskas, Me-O,
// SmartHeart, Monge, Reflex, Ganador, ANF, Nekko, KitCat, Cattyman). Giá và tên tham khảo thị trường Việt Nam, chỉ là dữ liệu demo. Sản phẩm kê đơn và vaccine KHÔNG hiện
// ở cửa hàng công khai (BR-SP-01); mọi sản phẩm còn lại có tồn ở chi nhánh 1 thì hiện.

export type Cat = 'Thức ăn' | 'Bánh thưởng & snack' | 'Đồ chơi' | 'Vệ sinh & chăm sóc' | 'Phụ kiện' | 'Ổ nằm & vận chuyển' | 'Thực phẩm chức năng' | 'Thuốc' | 'Vaccine';
export type SupKey = 'royal' | 'mars' | 'thaiviet' | 'petpro' | 'paws' | 'sachxinh' | 'virbac' | 'hanvet';

/** Danh mục mới (4 danh mục cũ: Thức ăn, Thuốc, Vaccine, Phụ kiện đã có). */
export const NEW_CATEGORIES: Cat[] = ['Bánh thưởng & snack', 'Đồ chơi', 'Vệ sinh & chăm sóc', 'Ổ nằm & vận chuyển', 'Thực phẩm chức năng'];

/** Ảnh dùng chung theo danh mục: file có sẵn ở FE/public/imgs (BE chỉ kiểm độ dài, FE hiện ảnh theo đường dẫn tương đối). Vaccine và thuốc kê đơn không cần ảnh. */
export const CATEGORY_IMAGE: Partial<Record<Cat, string>> = {
  'Thức ăn': '/imgs/Th_E1_BB_A9c_20_C4_83n_1770000789862_400x400.jpg',
  'Bánh thưởng & snack': '/imgs/B_C3_A1nh_20th_C6_B0_E1_BB_9Fng_1770000893862_400x400.jpg',
  'Đồ chơi': '/imgs/_C4_90_E1_BB_93_20ch_C6_A1i_1770000809538_400x400.jpg',
  'Vệ sinh & chăm sóc': '/imgs/V_E1_BB_87_20sinh_1770000849817_400x400.jpg',
  'Phụ kiện': '/imgs/Ph_E1_BB_A5_20ki_E1_BB_87n_1770000838627_400x400.jpg',
  'Ổ nằm & vận chuyển': '/imgs/V_E1_BA_ADn_20chuy_E1_BB_83n_1773891128636_400x400.jpg',
  'Thực phẩm chức năng': '/imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg',
  Thuốc: '/imgs/S_E1_BB_A9c_20kh_E1_BB_8Fe_1770000829303_400x400.jpg',
};

export interface SupplierRow { key: SupKey; name: string; phone: string; address: string }
export const SUPPLIERS: SupplierRow[] = [
  { key: 'hanvet', name: 'Dược phẩm Thú y Hanvet', phone: '02438765432', address: '88 Trường Chinh, Hà Nội' },
  { key: 'royal', name: 'Công ty Royal Canin Việt Nam', phone: '02838123456', address: 'KCN Tân Uyên, Bình Dương' },
  { key: 'mars', name: 'Mars Petcare Việt Nam', phone: '02838224455', address: 'KCN Việt Nam - Singapore, Bình Dương' },
  { key: 'thaiviet', name: 'Công ty CP Thú cưng Thái Việt', phone: '02437712345', address: '12 Phạm Hùng, Nam Từ Liêm, Hà Nội' },
  { key: 'petpro', name: 'Pet Pro Vina', phone: '02838990011', address: '45 Nguyễn Thị Minh Khai, Quận 3, TP. Hồ Chí Minh' },
  { key: 'paws', name: 'Paws & Co Phụ kiện Thú cưng', phone: '0983456789', address: '210 Nguyễn Trãi, Thanh Xuân, Hà Nội' },
  { key: 'sachxinh', name: 'Sạch Xinh Vệ sinh Thú cưng', phone: '0912778899', address: '67 Kim Mã, Ba Đình, Hà Nội' },
  { key: 'virbac', name: 'Virbac Việt Nam', phone: '02838445566', address: 'Tòa nhà Etown, Tân Bình, TP. Hồ Chí Minh' },
];
/** Nhà cung cấp đã ngừng hợp tác (tạo rồi đặt isActive=false) để màn nhà cung cấp có cả hai trạng thái. */
export const RETIRED_SUPPLIER = { name: 'Nhà phân phối Bảo Long (ngừng hợp tác)', phone: '0903221100', address: '5 Hàng Bài, Hoàn Kiếm, Hà Nội' };

/**
 * Một sản phẩm mới. `qty` là số lượng nhập đợt đầu (0 hoặc vắng = chưa nhập kho, nên không hiện ở cửa hàng). `flag`:
 *   low = tồn thấp hơn mức tối thiểu (cảnh báo); near = lô đầu sắp hết hạn (< 30 ngày) và đợt bổ sung có lô mới; expired = lô đầu đã hết hạn và đợt bổ sung có lô mới;
 *   top = nhập bổ sung ở phiếu thứ hai (hai lô để thấy FEFO).
 */
export interface Row {
  sku: string;
  name: string;
  unit: string;
  price: number;
  sup: SupKey;
  qty?: number;
  flag?: 'low' | 'near' | 'expired' | 'top';
  rx?: boolean;
  vaccine?: string;
  description?: string;
}

const dogFood: Row[] = [
  { sku: 'RC-MINI-PUPPY-2KG', name: 'Hạt Royal Canin Mini Puppy 2kg', unit: 'túi', price: 520_000, sup: 'royal', qty: 30, flag: 'top' },
  { sku: 'RC-MEDIUM-ADULT-4KG', name: 'Hạt Royal Canin Medium Adult 4kg', unit: 'túi', price: 780_000, sup: 'royal', qty: 18 },
  { sku: 'RC-MAXI-ADULT-4KG', name: 'Hạt Royal Canin Maxi Adult 4kg', unit: 'túi', price: 820_000, sup: 'royal', qty: 14 },
  { sku: 'RC-POODLE-ADULT-500G', name: 'Hạt Royal Canin Poodle Adult 500g', unit: 'túi', price: 165_000, sup: 'royal', qty: 40, flag: 'near' },
  { sku: 'RC-GOLDEN-ADULT-3KG', name: 'Hạt Royal Canin Golden Retriever Adult 3kg', unit: 'túi', price: 890_000, sup: 'royal', qty: 4, flag: 'low' },
  { sku: 'RC-PUG-ADULT-1.5KG', name: 'Hạt Royal Canin Pug Adult 1.5kg', unit: 'túi', price: 480_000, sup: 'royal', qty: 16 },
  { sku: 'PED-ADULT-BEEF-1.5KG', name: 'Hạt Pedigree Adult vị bò nướng 1.5kg', unit: 'túi', price: 125_000, sup: 'mars', qty: 60, flag: 'top' },
  { sku: 'PED-PUPPY-CHICKEN-1.5KG', name: 'Hạt Pedigree Puppy vị gà và sữa 1.5kg', unit: 'túi', price: 135_000, sup: 'mars', qty: 48 },
  { sku: 'PED-ADULT-BEEF-10KG', name: 'Hạt Pedigree Adult vị bò nướng 10kg', unit: 'bao', price: 690_000, sup: 'mars', qty: 12 },
  { sku: 'PED-POUCH-BEEF-130G', name: 'Pate Pedigree vị bò 130g', unit: 'gói', price: 18_000, sup: 'mars', qty: 240, flag: 'top' },
  { sku: 'PED-POUCH-CHICKEN-130G', name: 'Pate Pedigree vị gà 130g', unit: 'gói', price: 18_000, sup: 'mars', qty: 200 },
  { sku: 'SH-ADULT-BEEF-3KG', name: 'Hạt SmartHeart Adult vị bò nướng 3kg', unit: 'túi', price: 285_000, sup: 'petpro', qty: 25 },
  { sku: 'SH-PUPPY-3KG', name: 'Hạt SmartHeart Puppy 3kg', unit: 'túi', price: 295_000, sup: 'petpro', qty: 22 },
  { sku: 'MG-MEDIUM-ADULT-2.5KG', name: 'Hạt Monge Medium Adult 2.5kg', unit: 'túi', price: 460_000, sup: 'petpro', qty: 15 },
  { sku: 'MG-MINI-ADULT-800G', name: 'Hạt Monge Mini Adult 800g', unit: 'túi', price: 195_000, sup: 'petpro', qty: 28, flag: 'expired' },
  { sku: 'RF-MEDIUM-CHICKEN-3KG', name: 'Hạt Reflex Plus Medium Adult vị gà 3kg', unit: 'túi', price: 420_000, sup: 'petpro', qty: 12 },
  { sku: 'GA-ADULT-LAMB-3KG', name: 'Hạt Ganador Adult Lamb & Rice 3kg', unit: 'túi', price: 540_000, sup: 'petpro', qty: 3, flag: 'low' },
  { sku: 'ANF-6FREE-ADULT-2KG', name: 'Hạt ANF 6Free Adult 2kg', unit: 'túi', price: 690_000, sup: 'petpro', qty: 10 },
  { sku: 'ANF-ORGANIC-PUPPY-2KG', name: 'Hạt ANF Organic Puppy 2kg', unit: 'túi', price: 740_000, sup: 'petpro' },
  { sku: 'SH-SENIOR-3KG', name: 'Hạt SmartHeart Gold Senior 3kg', unit: 'túi', price: 330_000, sup: 'petpro' },
];

const catFood: Row[] = [
  { sku: 'RC-INDOOR-CAT-2KG', name: 'Hạt Royal Canin Indoor Adult mèo 2kg', unit: 'túi', price: 560_000, sup: 'royal', qty: 26, flag: 'top' },
  { sku: 'RC-KITTEN-2KG', name: 'Hạt Royal Canin Kitten 2kg', unit: 'túi', price: 590_000, sup: 'royal', qty: 20 },
  { sku: 'RC-STERILISED-2KG', name: 'Hạt Royal Canin Sterilised mèo triệt sản 2kg', unit: 'túi', price: 610_000, sup: 'royal', qty: 18 },
  { sku: 'RC-PERSIAN-2KG', name: 'Hạt Royal Canin Persian mèo Ba Tư 2kg', unit: 'túi', price: 620_000, sup: 'royal', qty: 9 },
  { sku: 'WK-ADULT-TUNA-1.2KG', name: 'Hạt Whiskas Adult vị cá ngừ 1.2kg', unit: 'túi', price: 95_000, sup: 'mars', qty: 70, flag: 'top' },
  { sku: 'WK-ADULT-MACKEREL-1.2KG', name: 'Hạt Whiskas Adult vị cá thu 1.2kg', unit: 'túi', price: 95_000, sup: 'mars', qty: 64 },
  { sku: 'WK-KITTEN-1.1KG', name: 'Hạt Whiskas Kitten vị cá biển 1.1kg', unit: 'túi', price: 98_000, sup: 'mars', qty: 36 },
  { sku: 'WK-PATE-SALMON-85', name: 'Pate Whiskas vị cá hồi 85g', unit: 'gói', price: 18_000, sup: 'mars', qty: 180, flag: 'top' },
  { sku: 'WK-PATE-TUNA-85', name: 'Pate Whiskas vị cá ngừ 85g', unit: 'gói', price: 18_000, sup: 'mars', qty: 160 },
  { sku: 'MEO-TUNA-1.2KG', name: 'Hạt Me-O Adult vị cá ngừ 1.2kg', unit: 'túi', price: 92_000, sup: 'thaiviet', qty: 55, flag: 'near' },
  { sku: 'MEO-KITTEN-1.1KG', name: 'Hạt Me-O Kitten vị cá thu 1.1kg', unit: 'túi', price: 99_000, sup: 'thaiviet', qty: 40 },
  { sku: 'MEO-GOLD-INDOOR-1.2KG', name: 'Hạt Me-O Gold Indoor 1.2kg', unit: 'túi', price: 125_000, sup: 'thaiviet', qty: 30 },
  { sku: 'MEO-POUCH-TUNA-80G', name: 'Pate Me-O vị cá ngừ 80g', unit: 'gói', price: 15_000, sup: 'thaiviet', qty: 220 },
  { sku: 'NEKKO-POUCH-CHICKEN-70G', name: 'Pate Nekko Gold vị gà 70g', unit: 'gói', price: 21_000, sup: 'thaiviet', qty: 150 },
  { sku: 'NEKKO-TUNA-JELLY-70G', name: 'Thạch Nekko vị cá ngừ 70g', unit: 'gói', price: 19_000, sup: 'thaiviet', qty: 140 },
  { sku: 'KC-ADULT-SEAFOOD-1.4KG', name: 'Hạt KitCat Adult vị hải sản 1.4kg', unit: 'túi', price: 85_000, sup: 'thaiviet', qty: 45 },
  { sku: 'CM-ADULT-MIX-1.2KG', name: 'Hạt Cattyman Adult hỗn hợp cá 1.2kg', unit: 'túi', price: 78_000, sup: 'thaiviet', qty: 2, flag: 'low' },
  { sku: 'RC-FIT32-2KG', name: 'Hạt Royal Canin Fit 32 mèo 2kg', unit: 'túi', price: 585_000, sup: 'royal' },
];

const treats: Row[] = [
  { sku: 'PED-DENTASTIX-S', name: 'Xương chải răng Pedigree Dentastix size S (7 que)', unit: 'gói', price: 78_000, sup: 'mars', qty: 70 },
  { sku: 'PED-DENTASTIX-M', name: 'Xương chải răng Pedigree Dentastix size M (7 que)', unit: 'gói', price: 98_000, sup: 'mars', qty: 55 },
  { sku: 'CM-CRUNCHY-TUNA-60G', name: 'Bánh thưởng Cattyman Crunchy cá ngừ 60g', unit: 'gói', price: 32_000, sup: 'thaiviet', qty: 90 },
  { sku: 'CM-CREAMY-CHICKEN-4X15G', name: 'Súp thưởng Cattyman Creamy vị gà (4 tuýp)', unit: 'gói', price: 38_000, sup: 'thaiviet', qty: 110, flag: 'near' },
  { sku: 'MEO-CREAMY-TUNA-4X15G', name: 'Súp thưởng Me-O Creamy vị cá ngừ (4 tuýp)', unit: 'gói', price: 36_000, sup: 'thaiviet', qty: 120 },
  { sku: 'SNK-JERKY-CHICKEN-100G', name: 'Thịt gà sấy khô cho chó mèo 100g', unit: 'gói', price: 55_000, sup: 'petpro', qty: 60 },
  { sku: 'SNK-JERKY-BEEF-100G', name: 'Thịt bò sấy khô cho chó 100g', unit: 'gói', price: 68_000, sup: 'petpro', qty: 48 },
  { sku: 'SNK-BONE-S', name: 'Xương gặm da bò size S', unit: 'cái', price: 25_000, sup: 'petpro', qty: 100 },
  { sku: 'SNK-BONE-M', name: 'Xương gặm da bò size M', unit: 'cái', price: 38_000, sup: 'petpro', qty: 80 },
  { sku: 'SNK-FREEZEDRIED-SALMON-30G', name: 'Cá hồi sấy lạnh 30g', unit: 'hộp', price: 75_000, sup: 'petpro', qty: 36 },
  { sku: 'SNK-TRAIN-100G', name: 'Bánh quy huấn luyện cho chó 100g', unit: 'gói', price: 42_000, sup: 'petpro', qty: 3, flag: 'low' },
  { sku: 'SNK-CATNIP-BISCUIT', name: 'Bánh quy catnip cho mèo 50g', unit: 'gói', price: 34_000, sup: 'thaiviet' },
];

const toys: Row[] = [
  { sku: 'TOY-BALL-RUBBER-S', name: 'Bóng cao su có chuông size S', unit: 'cái', price: 25_000, sup: 'paws', qty: 60 },
  { sku: 'TOY-BALL-RUBBER-M', name: 'Bóng cao su có chuông size M', unit: 'cái', price: 35_000, sup: 'paws', qty: 48 },
  { sku: 'TOY-ROPE-KNOT', name: 'Dây thừng cắn gặm 3 nút', unit: 'cái', price: 45_000, sup: 'paws', qty: 40 },
  { sku: 'TOY-SQUEAKY-DUCK', name: 'Vịt cao su kêu chít chít', unit: 'cái', price: 39_000, sup: 'paws', qty: 50 },
  { sku: 'TOY-PLUSH-BONE', name: 'Xương nhồi bông phát tiếng kêu', unit: 'cái', price: 55_000, sup: 'paws', qty: 32 },
  { sku: 'TOY-FRISBEE-RUBBER', name: 'Đĩa bay cao su cho chó', unit: 'cái', price: 68_000, sup: 'paws', qty: 24 },
  { sku: 'TOY-CAT-WAND', name: 'Cần câu mèo gắn lông vũ', unit: 'cái', price: 49_000, sup: 'paws', qty: 44 },
  { sku: 'TOY-CAT-MOUSE-3PCS', name: 'Chuột bông cho mèo (bộ 3 con)', unit: 'bộ', price: 35_000, sup: 'paws', qty: 70 },
  { sku: 'TOY-CAT-TUNNEL', name: 'Đường hầm chơi gấp gọn cho mèo', unit: 'cái', price: 165_000, sup: 'paws', qty: 12 },
  { sku: 'TOY-FEED-BALL', name: 'Bóng đựng thức ăn giải trí', unit: 'cái', price: 85_000, sup: 'paws', qty: 5, flag: 'low' },
  { sku: 'TOY-SCRATCH-BOARD', name: 'Bàn cào móng mèo bằng carton', unit: 'cái', price: 79_000, sup: 'paws', qty: 26 },
  { sku: 'TOY-CAT-LASER', name: 'Đèn chiếu điểm sáng chơi với mèo', unit: 'cái', price: 59_000, sup: 'paws' },
];

const hygiene: Row[] = [
  { sku: 'SH-DOG-OATMEAL-500', name: 'Sữa tắm chó yến mạch 500ml', unit: 'chai', price: 135_000, sup: 'sachxinh', qty: 36 },
  { sku: 'SH-CAT-SENSITIVE-250', name: 'Sữa tắm mèo cho da nhạy cảm 250ml', unit: 'chai', price: 118_000, sup: 'sachxinh', qty: 30 },
  { sku: 'SH-ANTITICK-250', name: 'Sữa tắm hỗ trợ trị ve rận 250ml', unit: 'chai', price: 145_000, sup: 'sachxinh', qty: 28 },
  { sku: 'CN-CONDITIONER-300', name: 'Dầu xả dưỡng lông mượt 300ml', unit: 'chai', price: 110_000, sup: 'sachxinh', qty: 24 },
  { sku: 'WIPE-80', name: 'Khăn ướt vệ sinh thú cưng (80 tờ)', unit: 'gói', price: 62_000, sup: 'sachxinh', qty: 80 },
  { sku: 'EAR-CLEAN-60', name: 'Dung dịch vệ sinh tai 60ml', unit: 'chai', price: 85_000, sup: 'sachxinh', qty: 34 },
  { sku: 'EYE-CLEAN-50', name: 'Nước vệ sinh mắt 50ml', unit: 'chai', price: 79_000, sup: 'sachxinh', qty: 30 },
  { sku: 'TOOTH-KIT', name: 'Bộ bàn chải và kem đánh răng cho thú cưng', unit: 'bộ', price: 95_000, sup: 'sachxinh', qty: 40 },
  { sku: 'DEOD-SPRAY-200', name: 'Xịt khử mùi thú cưng 200ml', unit: 'chai', price: 72_000, sup: 'sachxinh', qty: 45 },
  { sku: 'LITTER-TOFU-6L', name: 'Cát đậu nành vệ sinh cho mèo 6L', unit: 'túi', price: 135_000, sup: 'sachxinh', qty: 50 },
  { sku: 'LITTER-BENTONITE-10L', name: 'Cát vón bentonite 10L', unit: 'túi', price: 150_000, sup: 'sachxinh', qty: 40 },
  { sku: 'LITTER-CRYSTAL-5L', name: 'Cát thủy tinh khử mùi 5L', unit: 'túi', price: 175_000, sup: 'sachxinh', qty: 22 },
  { sku: 'POOP-BAG-ROLL', name: 'Túi nhặt phân (hộp 10 cuộn)', unit: 'hộp', price: 39_000, sup: 'sachxinh', qty: 90 },
  { sku: 'PAD-TRAIN-50', name: 'Tã lót vệ sinh huấn luyện (50 miếng)', unit: 'gói', price: 195_000, sup: 'sachxinh', qty: 20 },
  { sku: 'BRUSH-SLICKER', name: 'Lược chải lông slicker', unit: 'cái', price: 89_000, sup: 'sachxinh', qty: 30 },
  { sku: 'NAIL-CLIPPER', name: 'Kìm cắt móng thú cưng', unit: 'cái', price: 69_000, sup: 'sachxinh', qty: 4, flag: 'low' },
];

const accessories: Row[] = [
  { sku: 'VONG-CO-M', name: 'Vòng cổ size M', unit: 'cái', price: 75_000, sup: 'paws', qty: 40 },
  { sku: 'VONG-CO-L', name: 'Vòng cổ size L', unit: 'cái', price: 85_000, sup: 'paws', qty: 30 },
  { sku: 'DAY-DAT-M', name: 'Dây dắt có đệm tay size M', unit: 'cái', price: 95_000, sup: 'paws', qty: 35 },
  { sku: 'YEM-NGUC-S', name: 'Yếm ngực size S', unit: 'cái', price: 110_000, sup: 'paws', qty: 28 },
  { sku: 'YEM-NGUC-M', name: 'Yếm ngực size M', unit: 'cái', price: 125_000, sup: 'paws', qty: 24 },
  { sku: 'BAT-AN-INOX', name: 'Bát ăn inox chống trượt', unit: 'cái', price: 59_000, sup: 'paws', qty: 50 },
  { sku: 'BAT-AN-DOI', name: 'Bát đôi ăn uống kèm chân đế', unit: 'cái', price: 89_000, sup: 'paws', qty: 26 },
  { sku: 'BINH-NUOC-TREO', name: 'Bình nước treo chuồng 500ml', unit: 'cái', price: 49_000, sup: 'paws', qty: 32 },
  { sku: 'AO-THUN-S', name: 'Áo thun cho chó size S', unit: 'cái', price: 85_000, sup: 'paws', qty: 20 },
  { sku: 'AO-LEN-MEO', name: 'Áo len cho mèo', unit: 'cái', price: 89_000, sup: 'paws', qty: 16 },
  { sku: 'CHUONG-DEO-MEO', name: 'Chuông đeo cổ cho mèo', unit: 'cái', price: 15_000, sup: 'paws', qty: 100 },
  { sku: 'THE-TEN-KHAC', name: 'Thẻ tên thú cưng khắc tên', unit: 'cái', price: 35_000, sup: 'paws', qty: 60 },
  { sku: 'RO-MOM-M', name: 'Rọ mõm cho chó size M', unit: 'cái', price: 55_000, sup: 'paws' },
];

const beds: Row[] = [
  { sku: 'OM-NEM-M', name: 'Nệm ngủ tròn size M', unit: 'cái', price: 245_000, sup: 'paws', qty: 14 },
  { sku: 'OM-NEM-L', name: 'Nệm ngủ tròn size L', unit: 'cái', price: 345_000, sup: 'paws', qty: 10 },
  { sku: 'OM-HANG-MEO', name: 'Ổ nằm hình hang cho mèo', unit: 'cái', price: 285_000, sup: 'paws', qty: 12 },
  { sku: 'OM-BAT-LONG', name: 'Ổ nằm lòng chảo lông mịn', unit: 'cái', price: 195_000, sup: 'paws', qty: 16 },
  { sku: 'TUI-VC-TRONGSUOT', name: 'Túi vận chuyển mèo trong suốt', unit: 'cái', price: 320_000, sup: 'paws', qty: 8 },
  { sku: 'LONG-VC-M', name: 'Lồng vận chuyển nhựa size M', unit: 'cái', price: 410_000, sup: 'paws', qty: 9 },
  { sku: 'LONG-VC-L', name: 'Lồng vận chuyển nhựa size L', unit: 'cái', price: 520_000, sup: 'paws', qty: 6 },
  { sku: 'BALO-PHI-HANH', name: 'Balo phi hành gia vận chuyển thú cưng', unit: 'cái', price: 380_000, sup: 'paws', qty: 2, flag: 'low' },
];

const supplements: Row[] = [
  { sku: 'FS-OMEGA3-60', name: 'Dầu cá Omega-3 cho chó mèo (60 viên)', unit: 'lọ', price: 185_000, sup: 'virbac', qty: 24 },
  { sku: 'FS-LACTO-30', name: 'Men vi sinh cho chó mèo (30 gói)', unit: 'hộp', price: 145_000, sup: 'virbac', qty: 30 },
  { sku: 'FS-JOINT-60', name: 'Viên bổ khớp Glucosamine (60 viên)', unit: 'lọ', price: 235_000, sup: 'virbac', qty: 18 },
  { sku: 'FS-SKINCOAT-60', name: 'Viên hỗ trợ da và lông (60 viên)', unit: 'lọ', price: 195_000, sup: 'virbac', qty: 20 },
  { sku: 'FS-MILK-DOG-400', name: 'Sữa bột cho chó con 400g', unit: 'hộp', price: 285_000, sup: 'virbac', qty: 14 },
  { sku: 'FS-MILK-CAT-300', name: 'Sữa bột cho mèo con 300g', unit: 'hộp', price: 265_000, sup: 'virbac', qty: 16 },
  { sku: 'FS-LYSINE-GEL-60', name: 'Gel Lysine bổ sung cho mèo 60g', unit: 'tuýp', price: 168_000, sup: 'virbac', qty: 22 },
  { sku: 'FS-HAIRBALL-GEL-50', name: 'Gel hỗ trợ tiêu búi lông cho mèo 50g', unit: 'tuýp', price: 155_000, sup: 'virbac', qty: 26, flag: 'near' },
];

/** Thuốc không kê đơn (hiện ở cửa hàng) và thuốc kê đơn (chỉ phòng khám). Chỉ là tên sản phẩm trong catalog, không kèm liều dùng. */
const drugs: Row[] = [
  { sku: 'TH-TICK-SPOT-S', name: 'Thuốc nhỏ gáy hỗ trợ ve rận size S', unit: 'ống', price: 165_000, sup: 'virbac', qty: 40 },
  { sku: 'TH-TICK-SPOT-M', name: 'Thuốc nhỏ gáy hỗ trợ ve rận size M', unit: 'ống', price: 185_000, sup: 'virbac', qty: 36 },
  { sku: 'TH-EYE-DROP-10', name: 'Nước nhỏ mắt thú cưng 10ml', unit: 'lọ', price: 68_000, sup: 'hanvet', qty: 44 },
  { sku: 'TH-EAR-DROP-20', name: 'Dung dịch nhỏ tai thú cưng 20ml', unit: 'lọ', price: 95_000, sup: 'hanvet', qty: 32 },
  { sku: 'TH-WOUND-SPRAY-50', name: 'Xịt sát trùng vết thương ngoài da 50ml', unit: 'chai', price: 79_000, sup: 'hanvet', qty: 30 },
  { sku: 'TH-DEWORM-TAB', name: 'Thuốc tẩy giun dạng viên (vỉ 2 viên)', unit: 'vỉ', price: 45_000, sup: 'hanvet', qty: 60, flag: 'near' },
  { sku: 'CEPH-250', name: 'Cefalexin 250mg', unit: 'viên', price: 12_000, sup: 'hanvet', qty: 400, rx: true, description: 'Kháng sinh, chỉ bán theo đơn của bác sĩ.' },
  { sku: 'MET-250', name: 'Metronidazole 250mg', unit: 'viên', price: 6_000, sup: 'hanvet', qty: 500, rx: true, description: 'Chỉ bán theo đơn của bác sĩ.' },
  { sku: 'PRED-5', name: 'Prednisolone 5mg', unit: 'viên', price: 4_000, sup: 'hanvet', qty: 600, rx: true, description: 'Chỉ bán theo đơn của bác sĩ.' },
  { sku: 'DOXY-100', name: 'Doxycycline 100mg', unit: 'viên', price: 9_000, sup: 'hanvet', qty: 300, rx: true, description: 'Kháng sinh, chỉ bán theo đơn của bác sĩ.' },
  { sku: 'ENRO-50', name: 'Enrofloxacin 50mg', unit: 'viên', price: 10_000, sup: 'hanvet', qty: 350, rx: true, description: 'Kháng sinh, chỉ bán theo đơn của bác sĩ.' },
  { sku: 'FURO-20', name: 'Furosemide 20mg', unit: 'viên', price: 5_000, sup: 'hanvet', qty: 250, rx: true, description: 'Chỉ bán theo đơn của bác sĩ.' },
  { sku: 'OMEP-20', name: 'Omeprazole 20mg', unit: 'viên', price: 7_000, sup: 'hanvet', qty: 8, rx: true, flag: 'low', description: 'Chỉ bán theo đơn của bác sĩ.' },
  { sku: 'AMOX-CLAV-375', name: 'Amoxicillin + Clavulanate 375mg', unit: 'viên', price: 15_000, sup: 'hanvet', qty: 280, rx: true, description: 'Kháng sinh, chỉ bán theo đơn của bác sĩ.' },
];

/** Vaccine mới, mỗi loại gắn một loại vaccine đã có ở data.ts (`vaccineTypes`). */
const vaccines: Row[] = [
  { sku: 'VAC-NOBIVAC-RABIES', name: 'Vaccine Dại Nobivac Rabies (chó)', unit: 'liều', price: 140_000, sup: 'virbac', qty: 40, vaccine: 'dai-cho' },
  { sku: 'VAC-RABIES-CAT', name: 'Vaccine Dại cho mèo Rabisin', unit: 'liều', price: 150_000, sup: 'virbac', qty: 30, vaccine: 'dai-meo' },
  { sku: 'VAC-EURICAN-DHPPI', name: 'Vaccine 5 bệnh Eurican DHPPi2', unit: 'liều', price: 195_000, sup: 'virbac', qty: 24, vaccine: '5-benh-cho' },
  { sku: 'VAC-KENNEL-COUGH', name: 'Vaccine Ho cũi Nobivac KC', unit: 'liều', price: 210_000, sup: 'virbac', qty: 18, vaccine: 'ho-cui-cho' },
  { sku: 'VAC-PUREVAX-FEL4', name: 'Vaccine 4 bệnh mèo Purevax', unit: 'liều', price: 235_000, sup: 'virbac', qty: 3, flag: 'low', vaccine: '4-benh-meo' },
];

export const CATALOG: { cat: Cat; rows: Row[] }[] = [
  { cat: 'Thức ăn', rows: [...dogFood, ...catFood] },
  { cat: 'Bánh thưởng & snack', rows: treats },
  { cat: 'Đồ chơi', rows: toys },
  { cat: 'Vệ sinh & chăm sóc', rows: hygiene },
  { cat: 'Phụ kiện', rows: accessories },
  { cat: 'Ổ nằm & vận chuyển', rows: beds },
  { cat: 'Thực phẩm chức năng', rows: supplements },
  { cat: 'Thuốc', rows: drugs },
  { cat: 'Vaccine', rows: vaccines },
];

/** Danh mục có hạn dùng: sản phẩm thuộc đây quản lý lô và hạn (BR-SP-05 buộc cho thuốc kê đơn và vaccine). */
export const TRACKS_EXPIRY: ReadonlySet<Cat> = new Set<Cat>(['Thức ăn', 'Bánh thưởng & snack', 'Thực phẩm chức năng', 'Thuốc', 'Vaccine']);

/** Tỷ lệ giá nhập trên giá bán theo danh mục. */
export const COST_RATIO: Record<Cat, number> = {
  'Thức ăn': 0.78, 'Bánh thưởng & snack': 0.7, 'Đồ chơi': 0.6, 'Vệ sinh & chăm sóc': 0.7, 'Phụ kiện': 0.6, 'Ổ nằm & vận chuyển': 0.65, 'Thực phẩm chức năng': 0.68, Thuốc: 0.62, Vaccine: 0.75,
};

/** Ngày nhập (số ngày trước hôm nay) của phiếu đầu tiên của từng nhà cung cấp; mỗi nhà cung cấp một phiếu. */
export const SUPPLIER_RECEIPT_DAYS_AGO: Record<SupKey, number> = { mars: 75, royal: 70, thaiviet: 60, petpro: 50, paws: 45, sachxinh: 40, virbac: 35, hanvet: 38 };
/** Phiếu bổ sung thứ hai (cho sản phẩm cờ `top`, `near`, `expired`) nhập sau đó từng này ngày trước hôm nay. */
export const TOPUP_DAYS_AGO = 12;
