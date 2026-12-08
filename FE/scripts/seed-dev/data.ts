// Dữ liệu seed dev giai đoạn 1: chỉ dữ liệu, không import module nào của FE.
// Giá trị (tên sản phẩm, giá, giờ mở cửa, dịch vụ, khách, thú cưng) CHÉP từ dữ liệu mẫu của lớp mock
// (FE/src/shared/api/mock/*.mock.ts) để màn hình dev gặp lại đúng những cái tên quen thuộc.
// Mọi mốc ngày là SỐ NGÀY LỆCH so với "hôm nay giờ VN"; seed.ts quy ra ngày thật lúc chạy.

/** Miền email riêng của seed, không trùng `@petcare.vn` / `@store1.vn` của lớp mock. */
export const SEED_EMAIL_DOMAIN = 'petcare.local';

/**
 * Mật khẩu chung của mọi tài khoản dev (kể cả ADMIN trong create-admin.sql).
 * Đạt chính sách BR-TK-03 (>= 8 ký tự, có chữ và số), không chứa dấu nháy đơn (được nhúng trong SQL), và khác
 * mật khẩu tạm của mock ("Petcare123") vì cả mock lẫn BE đều từ chối mật khẩu mới trùng mật khẩu hiện tại.
 */
export const DEV_PASSWORD = 'Petcare@2026';

/** ADMIN do create-admin.sql tạo; đổi bằng biến môi trường SEED_ADMIN_EMAIL / SEED_ADMIN_PASSWORD. */
export const DEFAULT_ADMIN_EMAIL = `admin@${SEED_EMAIL_DOMAIN}`;

export type Species = 'DOG' | 'CAT' | 'OTHER';
export type StaffRole = 'SUPER_MANAGER' | 'BRANCH_MANAGER' | 'RECEPTIONIST' | 'VET' | 'CARETAKER';

export interface StaffSeed {
  email: string;
  /** 10 số `0xxxxxxxxx` (BE: `^0\d{9}$`). */
  phone: string;
  fullName: string;
  role: StaffRole;
}

export interface TimeRange {
  open: string;
  close: string;
}

export interface VaccineTypeSeed {
  /** Khóa nội bộ để sản phẩm / phác đồ tham chiếu; không gửi lên BE. */
  key: string;
  name: string;
  species: Species;
}

export interface ProductSeed {
  sku: string;
  name: string;
  /** Tên danh mục trong `categories`. */
  category: string;
  productType: 'GOODS' | 'DRUG' | 'VACCINE';
  isPrescription: boolean;
  tracksExpiry: boolean;
  /** Chỉ sản phẩm VACCINE (BR-SP-07). */
  vaccineTypeKey?: string;
  unit: string;
  /** Đồng. */
  price: number;
  description?: string;
}

export interface ServiceSeed {
  name: string;
  group: 'MEDICAL' | 'GROOMING' | 'BOARDING';
  /** Chỉ nhóm MEDICAL (BR-SP-06). */
  medicalType?: 'EXAM' | 'VACCINE';
  price: number;
  /** Luôn gửi tường minh: BE coi vắng là true, mock coi vắng là false. */
  priceIsFrom: boolean;
  description?: string;
  /** Chỉ nhóm BOARDING (BR-SP-04); cân nặng tối đa 2 chữ số thập phân. */
  kennelType?: { species: Species; maxWeightKg: number };
}

export interface ProtocolSeed {
  species: Species;
  vaccineTypeKey: string;
  doseNumber: number;
  intervalDays: number;
  minAgeWeeks: number;
  requiredForBoarding: boolean;
}

export interface SupplierSeed {
  name: string;
  /** 10–11 số bắt đầu bằng 0. */
  phone: string;
  address: string;
}

export interface ReceiptLineSeed {
  sku: string;
  quantity: number;
  unitCost: number;
  /** Chỉ sản phẩm quản lý hạn dùng. Sản phẩm không quản lý hạn dùng KHÔNG được có lô / hạn (BE từ chối khi xác nhận). */
  lot?: { number: string; expiryInDays: number };
}

export interface PetSeed {
  name: string;
  species: Species;
  sex: 'MALE' | 'FEMALE' | 'UNKNOWN';
  breed?: string;
  birthDate?: string;
  birthDateEstimated?: boolean;
  color?: string;
  isNeutered?: boolean;
}

export interface CustomerSeed {
  fullName: string;
  /** 10 số (mock chỉ nhận 10 số, BE nhận 10–11). */
  phone: string;
  email?: string;
  pets: PetSeed[];
}

const email = (local: string) => `${local}@${SEED_EMAIL_DOMAIN}`;

const MORNING: TimeRange = { open: '08:00', close: '12:00' };
const AFTERNOON: TimeRange = { open: '13:30', close: '19:00' };

export const SEED = {
  superManager: { email: email('ha.nguyen'), phone: '0901000001', fullName: 'Nguyễn Thanh Hà', role: 'SUPER_MANAGER' } satisfies StaffSeed,

  branch: {
    name: 'PetCare Tây Hồ',
    address: '25 Xuân Diệu, Quảng An, Tây Hồ, Hà Nội',
    phone: '0904567890',
    latitude: 21.0655,
    longitude: 105.823,
    acceptsAfterHoursEmergency: true,
    /** Thứ 1 = Hai … 7 = Chủ nhật (ISO). T2–T7 hai khoảng, Chủ nhật một khoảng — chép từ branch.mock.ts. */
    openingHours: [1, 2, 3, 4, 5, 6, 7].map((dayOfWeek) => ({
      dayOfWeek,
      ranges: dayOfWeek === 7 ? [MORNING] : [MORNING, AFTERNOON],
    })),
    /** Quota lịch hẹn mặc định theo nhóm (BR-LH-03). Nhóm BOARDING không có quota. */
    quotaDefaults: { MEDICAL: 3, GROOMING: 2 },
  },

  /** BRANCH_MANAGER phải có trước khi kích hoạt chi nhánh (BR-QT-04) và là người đặt giờ mở cửa (branch-v1 mục D). */
  branchManager: { email: email('hung.tran'), phone: '0901000002', fullName: 'Trần Quốc Hùng', role: 'BRANCH_MANAGER' } satisfies StaffSeed,

  /** Tạo sau khi chi nhánh đã ACTIVE. */
  branchStaff: [
    { email: email('mai.le'), phone: '0901000003', fullName: 'Lê Thị Mai', role: 'RECEPTIONIST' },
    { email: email('anh.pham'), phone: '0901000004', fullName: 'Phạm Ngọc Anh', role: 'RECEPTIONIST' },
    { email: email('khoi.vo'), phone: '0901000005', fullName: 'BS. Võ Minh Khôi', role: 'VET' },
    { email: email('hang.dang'), phone: '0901000006', fullName: 'BS. Đặng Thu Hằng', role: 'VET' },
    { email: email('tai.bui'), phone: '0901000007', fullName: 'Bùi Văn Tài', role: 'CARETAKER' },
    { email: email('lan.ngo'), phone: '0901000008', fullName: 'Ngô Thị Lan', role: 'CARETAKER' },
  ] satisfies StaffSeed[],

  categories: ['Thức ăn', 'Thuốc', 'Vaccine', 'Phụ kiện'],

  vaccineTypes: [
    { key: 'dai-cho', name: 'Dại', species: 'DOG' },
    { key: '5-benh-cho', name: '5 bệnh', species: 'DOG' },
    { key: 'ho-cui-cho', name: 'Ho cũi', species: 'DOG' },
    { key: 'dai-meo', name: 'Dại', species: 'CAT' },
    { key: '4-benh-meo', name: '4 bệnh', species: 'CAT' },
  ] satisfies VaccineTypeSeed[],

  products: [
    { sku: 'RC-MINI-2KG', name: 'Hạt Royal Canin Mini Adult 2kg', category: 'Thức ăn', productType: 'GOODS', isPrescription: false, tracksExpiry: false, unit: 'túi', price: 450_000 },
    { sku: 'WK-PATE-85', name: 'Pate Whiskas 85g', category: 'Thức ăn', productType: 'GOODS', isPrescription: false, tracksExpiry: false, unit: 'gói', price: 18_000 },
    { sku: 'VONG-CO-S', name: 'Vòng cổ size S', category: 'Phụ kiện', productType: 'GOODS', isPrescription: false, tracksExpiry: false, unit: 'cái', price: 65_000 },
    { sku: 'AMX-250', name: 'Amoxicillin 250mg', category: 'Thuốc', productType: 'DRUG', isPrescription: true, tracksExpiry: true, unit: 'viên', price: 8_000, description: 'Kháng sinh, chỉ bán theo đơn của bác sĩ.' },
    { sku: 'VITA-PET', name: 'Vitamin tổng hợp PetCare', category: 'Thuốc', productType: 'DRUG', isPrescription: false, tracksExpiry: true, unit: 'lọ', price: 120_000 },
    { sku: 'VAC-RABISIN', name: 'Vaccine Dại Rabisin', category: 'Vaccine', productType: 'VACCINE', isPrescription: false, tracksExpiry: true, vaccineTypeKey: 'dai-cho', unit: 'liều', price: 150_000 },
    { sku: 'VAC-DHPPI', name: 'Vaccine 5 bệnh Vanguard', category: 'Vaccine', productType: 'VACCINE', isPrescription: false, tracksExpiry: true, vaccineTypeKey: '5-benh-cho', unit: 'liều', price: 180_000 },
    { sku: 'VAC-FEL4', name: 'Vaccine 4 bệnh mèo Felocell', category: 'Vaccine', productType: 'VACCINE', isPrescription: false, tracksExpiry: true, vaccineTypeKey: '4-benh-meo', unit: 'liều', price: 220_000 },
  ] satisfies ProductSeed[],

  services: [
    { name: 'Khám tổng quát', group: 'MEDICAL', medicalType: 'EXAM', price: 150_000, priceIsFrom: false },
    { name: 'Tiêm phòng', group: 'MEDICAL', medicalType: 'VACCINE', price: 50_000, priceIsFrom: true, description: 'Công tiêm, chưa gồm tiền vaccine.' },
    { name: 'Tắm & sấy', group: 'GROOMING', price: 120_000, priceIsFrom: true },
    { name: 'Cắt tỉa lông', group: 'GROOMING', price: 250_000, priceIsFrom: true },
    { name: 'Chuồng chó nhỏ', group: 'BOARDING', price: 200_000, priceIsFrom: false, kennelType: { species: 'DOG', maxWeightKg: 10 } },
    { name: 'Chuồng chó lớn', group: 'BOARDING', price: 320_000, priceIsFrom: false, kennelType: { species: 'DOG', maxWeightKg: 35 } },
    { name: 'Chuồng mèo', group: 'BOARDING', price: 180_000, priceIsFrom: false, kennelType: { species: 'CAT', maxWeightKg: 8 } },
  ] satisfies ServiceSeed[],

  /** Một dòng phác đồ (chép từ catalog.mock.ts): mũi 1 vaccine 5 bệnh cho chó. */
  protocols: [
    { species: 'DOG', vaccineTypeKey: '5-benh-cho', doseNumber: 1, intervalDays: 21, minAgeWeeks: 6, requiredForBoarding: true },
  ] satisfies ProtocolSeed[],

  suppliers: [
    { name: 'Dược phẩm Thú y Hanvet', phone: '02438765432', address: '88 Trường Chinh, Hà Nội' },
    { name: 'Công ty Royal Canin Việt Nam', phone: '02838123456', address: 'KCN Tân Uyên, Bình Dương' },
  ] satisfies SupplierSeed[],

  /**
   * Một phiếu nhập đã xác nhận, nhập từ nhà cung cấp `suppliers[0]` cách đây 30 ngày. Ngày nhập ở quá khứ để có đủ lô:
   * hạn xa, sắp hết hạn (< 30 ngày, [CFG] stock.expiry_warning_days) và một lô ĐÃ hết hạn để thử FEFO. BE chỉ đòi hạn dùng
   * SAU ngày nhập và ngày nhập không ở tương lai, nên lô hết hạn tạo được (BR-KO-03). Lô chép từ inventory.mock.ts.
   */
  receipt: {
    daysAgo: 30,
    supplierIndex: 0,
    note: 'Nhập đợt đầu cho chi nhánh mới',
    lines: [
      { sku: 'RC-MINI-2KG', quantity: 24, unitCost: 380_000 },
      { sku: 'WK-PATE-85', quantity: 120, unitCost: 11_000 },
      { sku: 'VONG-CO-S', quantity: 40, unitCost: 35_000 },
      { sku: 'AMX-250', quantity: 500, unitCost: 5_000, lot: { number: 'AMX2501', expiryInDays: 400 } },
      { sku: 'AMX-250', quantity: 200, unitCost: 5_000, lot: { number: 'AMX2405', expiryInDays: 20 } },
      { sku: 'VITA-PET', quantity: 15, unitCost: 90_000, lot: { number: 'RB2401', expiryInDays: 260 } },
      { sku: 'VITA-PET', quantity: 2, unitCost: 90_000, lot: { number: 'RB2309', expiryInDays: -16 } },
      { sku: 'VAC-RABISIN', quantity: 40, unitCost: 110_000, lot: { number: 'VG2402', expiryInDays: 160 } },
      { sku: 'VAC-DHPPI', quantity: 30, unitCost: 140_000, lot: { number: 'VGD2406', expiryInDays: 300 } },
      { sku: 'VAC-FEL4', quantity: 20, unitCost: 170_000, lot: { number: 'FEL2407', expiryInDays: 210 } },
    ] satisfies ReceiptLineSeed[],
  },

  /** Khách tại quầy do lễ tân tạo. Anh Long và chị Hoa dùng chung SĐT (BR-KH-10): hồ sơ thứ hai nhận cảnh báo nghi trùng. */
  customers: [
    {
      fullName: 'Nguyễn Thu Trang',
      phone: '0912345678',
      email: `thu.trang@khach.${SEED_EMAIL_DOMAIN}`,
      pets: [
        { name: 'Mochi', species: 'CAT', sex: 'FEMALE', breed: 'Mèo Anh lông ngắn', birthDate: '2023-04-12', color: 'Xám xanh', isNeutered: true },
        { name: 'Bim', species: 'DOG', sex: 'MALE', breed: 'Poodle', birthDate: '2022-08-01', birthDateEstimated: true, color: 'Nâu đỏ', isNeutered: false },
      ],
    },
    {
      fullName: 'Lê Hoàng Long',
      phone: '0905111222',
      email: `hoang.long@khach.${SEED_EMAIL_DOMAIN}`,
      pets: [{ name: 'Lu', species: 'DOG', sex: 'MALE', breed: 'Phú Quốc', birthDate: '2021-02-10' }],
    },
    {
      fullName: 'Lê Thị Hoa',
      phone: '0905111222',
      pets: [{ name: 'Miu', species: 'CAT', sex: 'FEMALE' }],
    },
  ] satisfies CustomerSeed[],
};
