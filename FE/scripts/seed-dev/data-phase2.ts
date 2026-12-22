// Dữ liệu seed dev giai đoạn 2: chỉ dữ liệu, không import module nào của FE (kiểu và khách/thú giai đoạn 1 lấy từ data.ts).
// Mọi mốc ngày là SỐ NGÀY LỆCH so với "hôm nay giờ VN"; seed-phase2.ts quy ra ngày thật lúc chạy, nên báo cáo hay lịch
// luôn mang ngày hôm nay (BE dùng Clock của chính nó, script không backdate được).
// Tên và nội dung viết như dữ liệu thật của phòng khám, KHÔNG có nhãn [TEST].
import type { CustomerSeed, Species } from './data';

/** Khóa nhân viên giai đoạn 1 (email = `<khóa>@petcare.local`, xem data.ts). */
export type StaffKey = 'ha.nguyen' | 'hung.tran' | 'mai.le' | 'anh.pham' | 'khoi.vo' | 'hang.dang' | 'tai.bui' | 'lan.ngo';

export const STAFF_KEYS: readonly StaffKey[] = ['ha.nguyen', 'hung.tran', 'mai.le', 'anh.pham', 'khoi.vo', 'hang.dang', 'tai.bui', 'lan.ngo'];

export type PageKey = 'HOME_BANNER' | 'ABOUT' | 'POLICY' | 'FAQ';

export interface CatProtocolSeed {
  species: Species;
  /** Tên loại vaccine đã có ở giai đoạn 1 (tìm theo tên + loài). */
  vaccineTypeName: string;
  doseNumber: number;
  intervalDays: number;
  minAgeWeeks: number;
  requiredForBoarding: boolean;
}

export interface AppointmentSeed {
  /** Tên thú (duy nhất trong cả giai đoạn 1 + 2). */
  pet: string;
  /** Tên dịch vụ trong danh mục (data.ts). */
  service: string;
  /** Lệch ngày so với hôm nay; gặp ngày không có khung trống (nghỉ lễ) thì lùi tiếp sang ngày sau. */
  inDays: number;
  /** Giờ mong muốn; chọn khung còn trống gần nhất không sớm hơn. */
  preferredStart: string;
  note?: string;
}

export interface KennelSeed {
  code: string;
  /** Tên dịch vụ loại chuồng (BOARDING). */
  kennelType: string;
  note?: string;
}

export interface FutureBookingSeed {
  pet: string;
  kennelType: string;
  checkInInDays: number;
  checkOutInDays: number;
}

export interface CareLogSeed {
  by: 'tai.bui' | 'lan.ngo';
  eating: string;
  drinking: string;
  hygiene: string;
  activity: string;
  note: string;
  isAbnormal: boolean;
  /** Bản bổ sung (do chính người ghi thêm). */
  addendum?: string;
}

export interface StaySeed {
  pet: string;
  kennelType: string;
  kennelCode: string;
  nights: number;
  weightKg: number;
  healthCondition: string;
  belongings?: string;
  dietInstructions?: string;
  emergencyPhone: string;
}

export interface MedicalRecordSeed {
  examination: string;
  diagnosis: string;
  treatmentPlan: string;
  internalNote?: string;
  /** Lệch ngày so với hôm nay; BE chỉ nhắc khi nằm trong `reminder.follow_up_days_before` (3 ngày). */
  followUpInDays?: number;
}

export interface PrescriptionSeed {
  sku: string;
  quantity: number;
  dosageInstructions: string;
}

export type VisitKey = 'bim-tiem' | 'muop-tiem' | 'miu-kham' | 'lu-kham' | 'susu-tam' | 'nau-kham' | 'kem-kham';

export interface VisitSeed {
  key: VisitKey;
  pet: string;
  service: string;
  /** Người được gán (VET cho khám / tiêm, CARETAKER cho thẩm mỹ); null = để chưa gán cho lễ tân demo gán. */
  assignee: StaffKey | null;
  /** Dừng ở đâu: WAITING (đã tiếp nhận), CALLED (đã gọi, đang khám), COMPLETED (hoàn tất, Order sang PENDING). */
  stopAt: 'WAITING' | 'CALLED' | 'COMPLETED';
  weightKg?: number;
  /** Tên loại vaccine + SKU sản phẩm sẽ tiêm. */
  vaccine?: { typeName: string; species: Species; sku: string };
  record?: MedicalRecordSeed;
  prescription?: PrescriptionSeed;
}

export interface RetailLineSeed {
  sku: string;
  quantity: number;
}

export interface RetailOrderSeed {
  key: 'retail-diep' | 'retail-trang';
  /** Số điện thoại + họ tên của khách giai đoạn 1 / 2 (để tra id). */
  customerPhone: string;
  customerName: string;
  lines: RetailLineSeed[];
}

export interface PaymentSeed {
  /** Khóa lượt khám hoặc Order bán lẻ; nhiều khóa = thu gộp một phiếu (cùng khách, BR-TG-03). */
  orders: (VisitKey | RetailOrderSeed['key'])[];
  method: 'CASH' | 'TRANSFER';
}

export interface ArticleCategorySeed {
  key: string;
  name: string;
  slug: string;
}

export interface ArticleSeed {
  category: string;
  title: string;
  slug: string;
  summary: string;
  authorDisplayName: string;
  content: string;
  publish: boolean;
}

export interface FeedbackSeed {
  email: string;
  fullName: string;
  phone: string;
  topic: 'BRANCH_SERVICE' | 'WEBSITE';
  rating?: number;
  content: string;
}

const html = (...blocks: string[]) => blocks.join('');

export const PHASE2 = {
  /**
   * Giai đoạn 1 chỉ có phác đồ chó. Phác đồ mèo thêm ở đây (SUPER_MANAGER) để tiêm cho mèo được; không đặt cờ "bắt buộc khi
   * lưu trú" (BR-LT-05) để mèo nhận lưu trú không đòi tiêm trước.
   */
  catProtocols: [
    { species: 'CAT', vaccineTypeName: '4 bệnh', doseNumber: 1, intervalDays: 21, minAgeWeeks: 8, requiredForBoarding: false },
    { species: 'CAT', vaccineTypeName: '4 bệnh', doseNumber: 2, intervalDays: 365, minAgeWeeks: 11, requiredForBoarding: false },
    { species: 'CAT', vaccineTypeName: 'Dại', doseNumber: 1, intervalDays: 365, minAgeWeeks: 12, requiredForBoarding: false },
  ] satisfies CatProtocolSeed[],

  /**
   * Khách tại quầy thêm vào (giai đoạn 1 đã có Nguyễn Thu Trang, Lê Hoàng Long, Lê Thị Hoa). Khách không email (Diệp, Tuấn) để nhắc
   * qua Care Task gọi điện (BR-TB-02); Lê Thị Hoa của giai đoạn 1 cũng không email nên bé Miu là thú dựng Care Task tái khám.
   */
  customers: [
    {
      fullName: 'Phạm Quốc Khánh',
      phone: '0983112233',
      email: 'quoc.khanh@khach.petcare.local',
      pets: [{ name: 'Nâu', species: 'DOG', sex: 'MALE', breed: 'Corgi Pembroke', birthDate: '2023-09-15', color: 'Vàng trắng', isNeutered: false }],
    },
    {
      fullName: 'Võ Ngọc Diệp',
      phone: '0977445566',
      pets: [
        { name: 'Mướp', species: 'CAT', sex: 'FEMALE', breed: 'Mèo ta', birthDate: '2024-01-20', color: 'Tam thể', isNeutered: true },
        { name: 'Susu', species: 'DOG', sex: 'FEMALE', breed: 'Pug', birthDate: '2022-11-05', color: 'Vàng mơ', isNeutered: true },
      ],
    },
    {
      fullName: 'Đỗ Anh Tuấn',
      phone: '0968778899',
      pets: [
        { name: 'Tom', species: 'CAT', sex: 'MALE', breed: 'Mèo Ba Tư', birthDate: '2022-06-01', color: 'Trắng kem', isNeutered: true },
        { name: 'Kem', species: 'DOG', sex: 'FEMALE', breed: 'Golden Retriever', birthDate: '2021-05-08', color: 'Vàng kem', isNeutered: true },
      ],
    },
  ] satisfies CustomerSeed[],

  /** Lịch hẹn tương lai do lễ tân đặt hộ. Không đặt lịch Khám/Tiêm cho Miu và Lu: lịch như vậy hủy nhắc tái khám của hai bé (BR-TB-06). */
  appointments: [
    { pet: 'Susu', service: 'Khám tổng quát', inDays: 1, preferredStart: '09:00', note: 'Khám sức khỏe định kỳ' },
    { pet: 'Lu', service: 'Tắm & sấy', inDays: 1, preferredStart: '15:00', note: 'Tắm dịu da sau đợt điều trị' },
    { pet: 'Nâu', service: 'Tiêm phòng', inDays: 2, preferredStart: '10:00', note: 'Mũi 5 bệnh' },
    { pet: 'Kem', service: 'Cắt tỉa lông', inDays: 3, preferredStart: '14:00' },
    { pet: 'Tom', service: 'Khám tổng quát', inDays: 4, preferredStart: '09:30', note: 'Khám lại sau kỳ lưu trú' },
    { pet: 'Susu', service: 'Tiêm phòng', inDays: 5, preferredStart: '16:00', note: 'Mũi 5 bệnh' },
  ] satisfies AppointmentSeed[],

  kennels: [
    { code: 'CM-01', kennelType: 'Chuồng mèo', note: 'Gần cửa sổ, có đệm sưởi' },
    { code: 'CM-02', kennelType: 'Chuồng mèo', note: 'Có cây leo mini' },
    { code: 'CM-03', kennelType: 'Chuồng mèo' },
    { code: 'CN-01', kennelType: 'Chuồng chó nhỏ', note: 'Sàn chống trượt' },
    { code: 'CN-02', kennelType: 'Chuồng chó nhỏ' },
    { code: 'CL-01', kennelType: 'Chuồng chó lớn', note: 'Rộng 1,5 m x 1,2 m, có quạt thông gió' },
  ] satisfies KennelSeed[],
  /** Chuồng chuyển bảo trì sau khi tạo, để màn hình chuồng có đủ ba trạng thái (có thêm OCCUPIED lúc nhận thú). */
  maintenanceKennel: 'CN-02',

  /** Đặt chỗ lưu trú tương lai (BOOKED). Bim đã tiêm 5 bệnh trong ngày nên nhận được ngày mai; Kem chưa tiêm: đặt chỗ nhận cảnh báo thiếu mũi. */
  futureBookings: [
    { pet: 'Bim', kennelType: 'Chuồng chó nhỏ', checkInInDays: 1, checkOutInDays: 3 },
    { pet: 'Kem', kennelType: 'Chuồng chó lớn', checkInInDays: 4, checkOutInDays: 7 },
  ] satisfies FutureBookingSeed[],

  /** Thú đang lưu trú tại thời điểm chạy (nhận hôm nay) và nhật ký chăm sóc. */
  stay: {
    pet: 'Mochi',
    kennelType: 'Chuồng mèo',
    kennelCode: 'CM-01',
    nights: 3,
    weightKg: 4.2,
    healthCondition: 'Khỏe, tỉnh táo, lông mượt, đã tẩy giun tháng trước. Mắt mũi sạch, không có dấu hiệu ve bọ.',
    belongings: 'Đệm nằm, chuột đồ chơi, 1 gói hạt Royal Canin Indoor',
    dietInstructions: 'Hạt Indoor 2 bữa/ngày (sáng, tối), mỗi bữa khoảng 45 g. Không cho ăn cá sống.',
    emergencyPhone: '0912345678',
  } satisfies StaySeed,
  careLogs: [
    {
      by: 'tai.bui',
      eating: 'Ăn hết khẩu phần bữa sáng (khoảng 45 g hạt)',
      drinking: 'Uống đủ nước',
      hygiene: 'Đi vệ sinh bình thường, đã dọn khay cát',
      activity: 'Làm quen chuồng, nằm trên đệm, thỉnh thoảng đi dạo trong chuồng',
      note: 'Bé hơi nhút nhát lúc mới vào nhưng đã ăn tốt và cho phép vuốt ve.',
      isAbnormal: false,
      addendum: 'Bổ sung: sau 30 phút bé đã chơi với chuột đồ chơi và uống thêm nước.',
    },
    {
      by: 'lan.ngo',
      eating: 'Ăn khoảng một nửa bữa chiều',
      drinking: 'Uống nước ít hơn buổi sáng',
      hygiene: 'Chải lông nhẹ, lông không rối',
      activity: 'Nằm ở góc chuồng nhiều, chưa chơi đồ chơi',
      note: 'Bé còn lạ chỗ nên ăn ít hơn bình thường. Sẽ theo dõi thêm bữa tối.',
      isAbnormal: false,
    },
    {
      by: 'tai.bui',
      eating: 'Ăn lại được khoảng 3/4 bữa tối',
      drinking: 'Uống nước bình thường',
      hygiene: 'Đã dọn khay cát',
      activity: 'Tỉnh táo, đi lại nhiều hơn buổi chiều',
      note: 'Bé nôn nhẹ một lần sau bữa tối (lượng nhỏ, có búi lông). Đã dọn sạch, tiếp tục theo dõi và sẽ báo bác sĩ nếu tái diễn.',
      isAbnormal: true,
    },
  ] satisfies CareLogSeed[],

  /** Chu trình trả thú trọn vẹn: nhận → bắt đầu trả → thu Order lưu trú → giao thú (Order BOARDING phải PAID trước khi giao, BR-LT-09). */
  checkoutCycle: {
    pet: 'Tom',
    kennelType: 'Chuồng mèo',
    kennelCode: 'CM-02',
    nights: 1,
    weightKg: 5.1,
    healthCondition: 'Khỏe, lông dày hơi rối, đã được chải trước khi gửi.',
    belongings: 'Ổ nằm riêng',
    emergencyPhone: '0968778899',
    method: 'TRANSFER',
  } satisfies StaySeed & { method: 'CASH' | 'TRANSFER' },

  /**
   * Các lượt khám hôm nay. Dừng ở: Bim, Mướp, Miu, Lu, Susu hoàn tất; Nâu đã gọi (đang khám); Kem còn chờ và chưa gán (để lễ tân demo gán).
   * Miu và Lu có ngày tái khám: Miu thuộc khách không email nên ST04 sinh Care Task gọi điện, Lu thuộc khách có email nên ST04 gửi thư.
   */
  visits: [
    { key: 'bim-tiem', pet: 'Bim', service: 'Tiêm phòng', assignee: 'khoi.vo', stopAt: 'COMPLETED', weightKg: 6.4, vaccine: { typeName: '5 bệnh', species: 'DOG', sku: 'VAC-DHPPI' } },
    { key: 'muop-tiem', pet: 'Mướp', service: 'Tiêm phòng', assignee: 'hang.dang', stopAt: 'COMPLETED', weightKg: 3.6, vaccine: { typeName: '4 bệnh', species: 'CAT', sku: 'VAC-FEL4' } },
    {
      key: 'miu-kham',
      pet: 'Miu',
      service: 'Khám tổng quát',
      assignee: 'hang.dang',
      stopAt: 'COMPLETED',
      weightKg: 3.9,
      record: {
        examination: 'Mèo cái 1 tuổi, ăn kém 2 ngày, thỉnh thoảng hắt hơi, chảy ít dịch mũi trong. Thân nhiệt 39,1 độ C, phổi nghe rì rào rõ, hạch dưới hàm hơi sưng.',
        diagnosis: 'Viêm đường hô hấp trên nhẹ',
        treatmentPlan: 'Kháng sinh 7 ngày, giữ ấm, vệ sinh mắt mũi bằng nước muối sinh lý, theo dõi ăn uống. Tái khám sau 2 ngày để đánh giá lại.',
        internalNote: 'Chủ nhà chưa có email, nhắc tái khám bằng điện thoại.',
        followUpInDays: 2,
      },
      prescription: { sku: 'AMX-250', quantity: 7, dosageInstructions: 'Ngày 2 lần, mỗi lần 1/2 viên (nghiền nhỏ trộn pate), sau ăn, dùng đủ 7 ngày.' },
    },
    {
      key: 'lu-kham',
      pet: 'Lu',
      service: 'Khám tổng quát',
      assignee: 'khoi.vo',
      stopAt: 'COMPLETED',
      weightKg: 17.5,
      record: {
        examination: 'Chó đực 5 tuổi, ngứa và rụng lông vùng bụng, gãi nhiều về đêm. Da đỏ, có vài mảng khô, không thấy ve bọ chét.',
        diagnosis: 'Viêm da dị ứng nhẹ',
        treatmentPlan: 'Tắm bằng sữa tắm dịu da 2 lần mỗi tuần, kháng sinh 5 ngày phòng nhiễm khuẩn thứ phát, theo dõi vùng da bụng.',
        internalNote: 'Hỏi chủ về thức ăn mới đổi gần đây.',
        followUpInDays: 3,
      },
      prescription: { sku: 'AMX-250', quantity: 10, dosageInstructions: 'Ngày 2 lần, mỗi lần 1 viên sau ăn, dùng 5 ngày.' },
    },
    { key: 'susu-tam', pet: 'Susu', service: 'Tắm & sấy', assignee: 'tai.bui', stopAt: 'COMPLETED' },
    { key: 'nau-kham', pet: 'Nâu', service: 'Khám tổng quát', assignee: 'khoi.vo', stopAt: 'CALLED', weightKg: 9.2 },
    { key: 'kem-kham', pet: 'Kem', service: 'Khám tổng quát', assignee: null, stopAt: 'WAITING' },
  ] satisfies VisitSeed[],

  retailOrders: [
    {
      key: 'retail-diep',
      customerPhone: '0977445566',
      customerName: 'Võ Ngọc Diệp',
      lines: [
        { sku: 'WK-PATE-85', quantity: 6 },
        { sku: 'VONG-CO-S', quantity: 1 },
      ],
    },
    {
      key: 'retail-trang',
      customerPhone: '0912345678',
      customerName: 'Nguyễn Thu Trang',
      lines: [
        { sku: 'RC-MINI-2KG', quantity: 2 },
        { sku: 'WK-PATE-85', quantity: 4 },
      ],
    },
  ] satisfies RetailOrderSeed[],

  /**
   * Thu tiền (lễ tân giữ ca). Còn lại ở "Chờ thu": lượt khám của Lu và Order bán lẻ của chị Trang. Phiếu thứ ba thu gộp ba Order
   * của chị Diệp (BR-TG-03).
   */
  payments: [
    { orders: ['bim-tiem'], method: 'CASH' },
    { orders: ['miu-kham'], method: 'TRANSFER' },
    { orders: ['muop-tiem', 'susu-tam', 'retail-diep'], method: 'CASH' },
  ] satisfies PaymentSeed[],

  content: {
    categories: [
      { key: 'suc-khoe', name: 'Sức khỏe & tiêm phòng', slug: 'suc-khoe-tiem-phong' },
      { key: 'cham-soc', name: 'Dinh dưỡng & chăm sóc', slug: 'dinh-duong-cham-soc' },
      { key: 'luu-tru', name: 'Lưu trú & đồng hành', slug: 'luu-tru-dong-hanh' },
    ] satisfies ArticleCategorySeed[],

    articles: [
      {
        category: 'suc-khoe',
        title: 'Lịch tiêm phòng cho chó con: những mũi cần có trong năm đầu',
        slug: 'lich-tiem-phong-cho-cho-con-nam-dau',
        summary: 'Chó con thường bắt đầu tiêm từ 6 đến 8 tuần tuổi. Bài viết tóm tắt các mũi cơ bản, khoảng cách giữa các mũi và những điều cần chú ý trước, sau khi tiêm.',
        authorDisplayName: 'BS. Võ Minh Khôi',
        publish: true,
        content: html(
          '<p>Chó con được bảo vệ phần nào nhờ kháng thể từ sữa mẹ, nhưng lượng kháng thể này giảm dần trong vài tuần đầu đời. Vì vậy lịch tiêm phòng trong năm đầu quyết định bé có được bảo vệ đủ trước các bệnh truyền nhiễm nguy hiểm hay không.</p>',
          '<h2>Những mũi cơ bản</h2>',
          '<ul>',
          '<li><strong>Vaccine 5 bệnh</strong>: phòng các bệnh truyền nhiễm phổ biến ở chó như care, parvo, viêm gan truyền nhiễm. Mũi đầu thường tiêm từ 6 đến 8 tuần tuổi.</li>',
          '<li><strong>Vaccine dại</strong>: thường tiêm từ khoảng 12 tuần tuổi và nhắc lại hằng năm theo hướng dẫn của bác sĩ.</li>',
          '<li><strong>Vaccine ho cũi</strong>: nên cân nhắc nếu bé hay đến nơi đông chó như khách sạn thú cưng, lớp huấn luyện hoặc công viên.</li>',
          '</ul>',
          '<h2>Khoảng cách giữa các mũi</h2>',
          '<p>Các mũi nhắc lại thường cách nhau khoảng 3 đến 4 tuần cho đến khi bé đủ 16 tuần tuổi, sau đó nhắc lại mỗi năm. Hệ thống PetCare gợi ý mũi kế tiếp dựa trên phác đồ của từng loại vaccine, còn quyết định cuối cùng do bác sĩ đưa ra theo thể trạng của bé.</p>',
          '<h2>Trước và sau khi tiêm</h2>',
          '<ol>',
          '<li>Trước khi tiêm: bé khỏe, ăn uống và đi vệ sinh bình thường, đã tẩy giun theo lịch.</li>',
          '<li>Sau khi tiêm: theo dõi bé trong 24 đến 48 giờ. Mệt nhẹ, ăn ít hơn thường ngày là bình thường.</li>',
          '<li>Trong 7 ngày đầu: hạn chế tắm và tiếp xúc với chó lạ.</li>',
          '<li>Đưa bé đi khám ngay nếu thấy sưng mặt, khó thở, nôn nhiều hoặc li bì.</li>',
          '</ol>',
          '<p>Lưu ý: khi đặt lưu trú tại PetCare, chỉ các mũi tiêm được ghi nhận trong hệ thống của phòng khám mới được tính vào điều kiện nhận thú.</p>',
        ),
      },
      {
        category: 'suc-khoe',
        title: 'Mèo bỏ ăn hơn một ngày: khi nào cần đưa đi khám?',
        slug: 'meo-bo-an-hon-mot-ngay-khi-nao-can-di-kham',
        summary: 'Mèo nhịn ăn kéo dài có thể dẫn đến tổn thương gan. Đây là những dấu hiệu giúp bạn quyết định có nên đưa bé đi khám ngay hay không.',
        authorDisplayName: 'BS. Đặng Thu Hằng',
        publish: true,
        content: html(
          '<p>Khác với chó, mèo rất nhạy cảm khi nhịn ăn. Một bé mèo bỏ ăn quá 24 đến 48 giờ có nguy cơ bị gan nhiễm mỡ, nhất là các bé thừa cân. Vì vậy bỏ ăn ở mèo không nên chờ thêm vài ngày xem sao.</p>',
          '<h2>Đưa bé đi khám ngay nếu kèm theo</h2>',
          '<ul>',
          '<li>Nôn nhiều lần trong ngày hoặc tiêu chảy kéo dài.</li>',
          '<li>Lờ đờ, nằm một chỗ, trốn vào góc tối.</li>',
          '<li>Thở nhanh, thở há miệng hoặc có tiếng khò khè.</li>',
          '<li>Mèo đực rặn nhiều nhưng không đi tiểu được (có thể là tắc nghẽn đường tiểu, cần xử lý khẩn cấp).</li>',
          '<li>Sốt, mắt vàng hoặc nướu nhợt nhạt.</li>',
          '</ul>',
          '<h2>Theo dõi tại nhà trong lúc chờ</h2>',
          '<p>Ghi lại lần ăn gần nhất, lượng nước uống và số lần đi vệ sinh để bác sĩ nắm tình hình nhanh hơn. Có thể làm ấm thức ăn ướt để mùi thơm hơn, đặt bát ở nơi yên tĩnh. Không tự cho bé uống thuốc dành cho người vì nhiều loại thuốc rất độc với mèo.</p>',
          '<p>Nếu bé là mèo cao tuổi hoặc đang có bệnh nền, hãy rút ngắn thời gian chờ và liên hệ phòng khám sớm.</p>',
        ),
      },
      {
        category: 'suc-khoe',
        title: 'Ve và bọ chét ở chó mèo: nhận biết và phòng ngừa',
        slug: 've-bo-chet-o-cho-meo-nhan-biet-va-phong-ngua',
        summary: 'Bản nháp: dấu hiệu nhận biết ve, bọ chét và các cách phòng ngừa an toàn.',
        authorDisplayName: 'Đội ngũ PetCare Tây Hồ',
        publish: false,
        content: html(
          '<p>Ve và bọ chét không chỉ gây ngứa mà còn truyền nhiều bệnh cho chó mèo. Bài viết sẽ hướng dẫn cách kiểm tra lông da, chọn thuốc phòng phù hợp độ tuổi và cân nặng, và vệ sinh nơi ở.</p>',
          '<h2>Dấu hiệu nhận biết</h2>',
          '<ul>',
          '<li>Gãi, cắn vào da liên tục, đặc biệt ở vùng đuôi, bụng và sau tai.</li>',
          '<li>Thấy các hạt đen nhỏ (phân bọ chét) trên lông.</li>',
          '</ul>',
        ),
      },
      {
        category: 'cham-soc',
        title: 'Chọn thức ăn theo độ tuổi: chó con, mèo trưởng thành và bé lớn tuổi',
        slug: 'chon-thuc-an-theo-do-tuoi-cho-cho-meo',
        summary: 'Nhu cầu dinh dưỡng thay đổi theo từng giai đoạn sống. Cách đọc nhãn và chia khẩu phần đơn giản để bé luôn đủ chất mà không thừa cân.',
        authorDisplayName: 'Đội ngũ PetCare Tây Hồ',
        publish: true,
        content: html(
          '<p>Thức ăn cho bé cưng không có một công thức chung. Chó con cần nhiều năng lượng và đạm để lớn, trong khi bé trưởng thành cần duy trì cân nặng và bé lớn tuổi cần khẩu phần dễ tiêu hóa hơn.</p>',
          '<h2>Đọc nhãn thức ăn</h2>',
          '<ul>',
          '<li>Chọn sản phẩm ghi rõ giai đoạn sống (con, trưởng thành, lớn tuổi) và nhóm kích cỡ giống.</li>',
          '<li>Thành phần đứng đầu danh sách nên là nguồn đạm động vật rõ ràng.</li>',
          '<li>Xem hướng dẫn chia khẩu phần theo cân nặng, rồi điều chỉnh theo mức vận động của bé.</li>',
          '</ul>',
          '<h2>Chia khẩu phần</h2>',
          '<p>Chó con nên ăn 3 đến 4 bữa nhỏ mỗi ngày, bé trưởng thành 2 bữa. Mèo thích ăn nhiều bữa nhỏ và luôn cần nước sạch; thức ăn ướt giúp mèo bổ sung nước tốt hơn.</p>',
          '<h2>Đổi thức ăn từ từ</h2>',
          '<p>Khi đổi hãng hoặc đổi dòng sản phẩm, hãy trộn thức ăn mới vào thức ăn cũ theo tỷ lệ tăng dần trong 7 đến 10 ngày để tránh rối loạn tiêu hóa.</p>',
          '<p>Nếu bé có bệnh nền như dị ứng da, bệnh thận hoặc tiểu đường, hãy hỏi bác sĩ trước khi chọn loại thức ăn.</p>',
        ),
      },
      {
        category: 'cham-soc',
        title: 'Tắm cho thú cưng tại nhà: bao lâu một lần và cần chuẩn bị gì?',
        slug: 'tam-cho-thu-cung-tai-nha-bao-lau-mot-lan',
        summary: 'Tắm quá nhiều hay quá ít đều ảnh hưởng đến da lông. Hướng dẫn tần suất, cách tắm và những lỗi thường gặp khi tắm tại nhà.',
        authorDisplayName: 'Đội ngũ PetCare Tây Hồ',
        publish: true,
        content: html(
          '<p>Với phần lớn chó khỏe mạnh, tắm khoảng 2 đến 4 tuần một lần là đủ. Mèo tự liếm lông sạch nên thường chỉ cần tắm khi bị bẩn hoặc theo hướng dẫn của bác sĩ. Bé có bệnh da nên theo chỉ định riêng.</p>',
          '<h2>Chuẩn bị</h2>',
          '<ul>',
          '<li>Sữa tắm dành riêng cho chó mèo, không dùng sữa tắm của người.</li>',
          '<li>Khăn khô, máy sấy để mức ấm nhẹ, lược chải lông.</li>',
          '<li>Thảm chống trượt đặt trong chậu hoặc bồn tắm.</li>',
          '</ul>',
          '<h2>Các bước tắm</h2>',
          '<ol>',
          '<li>Chải lông trước để gỡ rối và lông rụng.</li>',
          '<li>Làm ướt từ cổ xuống thân, tránh nước vào tai và mắt.</li>',
          '<li>Thoa sữa tắm, massage nhẹ, xả thật sạch.</li>',
          '<li>Lau khô bằng khăn rồi sấy ở mức ấm, giữ máy sấy cách da một khoảng.</li>',
          '</ol>',
          '<h2>Khi nào nên nhờ phòng khám</h2>',
          '<p>Bé có lông dày hoặc rối nặng, sợ nước, đang mang vết thương hoặc có bệnh da nên được tắm tại cơ sở chuyên nghiệp. PetCare có dịch vụ Tắm &amp; sấy và Cắt tỉa lông, đặt lịch trực tuyến trước ít nhất 24 giờ.</p>',
        ),
      },
      {
        category: 'luu-tru',
        title: 'Gửi thú cưng đi xa: chuẩn bị gì trước khi lưu trú tại PetCare Tây Hồ?',
        slug: 'chuan-bi-truoc-khi-gui-thu-cung-luu-tru',
        summary: 'Điều kiện tiêm phòng, thời gian nhận trả thú, đồ mang theo và cách theo dõi nhật ký chăm sóc hằng ngày khi bé ở lại phòng khám.',
        authorDisplayName: 'Đội ngũ PetCare Tây Hồ',
        publish: true,
        content: html(
          '<p>Chuyến đi xa sẽ nhẹ nhàng hơn khi bạn biết bé cưng được chăm sóc chu đáo. Dưới đây là những điều nên chuẩn bị trước khi gửi bé tại PetCare Tây Hồ.</p>',
          '<h2>Đặt chỗ</h2>',
          '<ul>',
          '<li>Mỗi đợt lưu trú từ 1 đến 30 đêm. Đặt trực tuyến trước ngày nhận ít nhất 1 ngày, hoặc đặt tại quầy nếu còn chỗ.</li>',
          '<li>Chọn loại chuồng phù hợp với loài và cân nặng của bé.</li>',
          '<li>Hủy muộn hoặc không đến nhận chỗ sẽ được tính vào giới hạn đặt lịch trực tuyến của tài khoản.</li>',
          '</ul>',
          '<h2>Điều kiện tiêm phòng</h2>',
          '<p>Với chó, bé cần có mũi vaccine 5 bệnh còn hạn và được ghi nhận trong hệ thống của PetCare. Mũi tiêm ở nơi khác không được tính, nên nếu bé chưa tiêm tại đây, hãy đặt lịch tiêm trước ngày gửi.</p>',
          '<h2>Đồ mang theo</h2>',
          '<ul>',
          '<li>Đệm hoặc ổ nằm quen thuộc, đồ chơi yêu thích.</li>',
          '<li>Thức ăn quen thuộc kèm hướng dẫn chia bữa; thuốc đang dùng (nếu có) ghi rõ liều.</li>',
          '<li>Số điện thoại liên hệ khẩn để chúng tôi gọi ngay khi cần.</li>',
          '</ul>',
          '<h2>Nhận trả thú và nhật ký chăm sóc</h2>',
          '<p>Nhận và trả thú trong giờ mở cửa; giờ trả quy định là 12:00, trả muộn hơn sẽ tính thêm một đêm. Mỗi ngày nhân viên chăm sóc ghi nhật ký ăn uống, vệ sinh và hoạt động của bé, bạn xem được ngay trong tài khoản. Thú cưng chỉ được giao lại sau khi hóa đơn lưu trú đã thanh toán.</p>',
        ),
      },
    ] satisfies ArticleSeed[],

    /**
     * Nội dung 4 trang tĩnh theo cấu trúc FE đề xuất (FE/src/shared/constants/page-content.ts, PAGE_SCHEMAS): BE chỉ kiểm "là object" tối đa
     * 64 KB, nên đúng cấu trúc này mới hiện ra ở trang công khai. Giới hạn độ dài từng trường nằm trong PAGE_LIMITS của FE; test seed kiểm lại.
     * Chữ viết theo đúng luật của hệ thống (đặt lịch trước 24 giờ, hủy muộn dưới 12 giờ, lưu trú 1–30 đêm, thú chỉ được giao sau khi thanh toán).
     */
    pages: {
      HOME_BANNER: {
        headline: 'Pet\nCare Tây Hồ',
        subheadline: 'Tận tâm chăm sóc\nbé cưng của bạn',
        ctaLabel: 'Đặt Lịch Ngay',
        heroStat: { value: '2.500+', label: 'Chủ thú cưng\ntin tưởng' },
        stats: [
          { value: '10K+', label: 'Lượt khám và tiêm phòng' },
          { value: '8', label: 'Bác sĩ và nhân viên' },
          { value: '7/7', label: 'Mở cửa các ngày trong tuần' },
          { value: '4.9/5', label: 'Điểm hài lòng của khách' },
        ],
      },
      ABOUT: {
        stats: [
          { value: '2.500+', label: 'Chủ thú cưng tin tưởng' },
          { value: '6', label: 'Năm kinh nghiệm' },
          { value: '8', label: 'Bác sĩ và nhân viên' },
          { value: '4.9/5', label: 'Điểm hài lòng trung bình' },
        ],
        values: [
          { title: 'Tận tâm', description: 'Mỗi bé cưng được khám, chăm sóc và theo dõi như thành viên trong gia đình.' },
          { title: 'Minh bạch', description: 'Giá dịch vụ, vaccine và thuốc được báo rõ trước khi thực hiện; hóa đơn chi tiết từng khoản.' },
          { title: 'An toàn', description: 'Vaccine quản lý theo từng lô và hạn dùng, chuồng lưu trú được vệ sinh và theo dõi mỗi ngày.' },
          { title: 'Chuyên nghiệp', description: 'Bác sĩ thú y và nhân viên chăm sóc được phân công rõ ràng, hồ sơ sức khỏe của bé lưu đầy đủ.' },
        ],
      },
      POLICY: {
        terms: {
          lead: 'Những cam kết hai chiều giữa bạn và PetCare khi đặt lịch, mua sắm hoặc sử dụng dịch vụ khám, tiêm phòng, thẩm mỹ và lưu trú cho thú cưng.',
          updatedOn: '30/10/2026',
          sections: [
            {
              heading: 'Tài khoản của bạn',
              body: [
                'Mỗi tài khoản gắn với một địa chỉ email đã xác thực. Bạn chịu trách nhiệm bảo mật mật khẩu và mọi hoạt động từ tài khoản của mình.',
                'Chúng tôi có thể tạm khóa tài khoản có dấu hiệu bất thường hoặc bị lạm dụng để bảo vệ quyền lợi của bạn và của các khách hàng khác.',
              ].join('\n'),
            },
            {
              heading: 'Đặt lịch hẹn',
              body: [
                'Bạn đặt lịch trực tuyến trước giờ hẹn ít nhất 24 giờ và tối đa 30 ngày. Cần gấp hơn, vui lòng đến trực tiếp hoặc gọi cho chi nhánh để lễ tân hỗ trợ.',
                'Bạn có thể đổi giờ tối đa 3 lần cho mỗi lịch hẹn. Hủy lịch khi còn dưới 12 giờ trước giờ hẹn, hoặc không đến theo lịch, được tính là vi phạm. Đủ 3 vi phạm trong 90 ngày, bạn sẽ tạm thời không đặt được lịch trực tuyến trong 30 ngày; lễ tân vẫn đặt hộ được tại quầy.',
              ].join('\n'),
            },
            {
              heading: 'Lưu trú thú cưng',
              body: [
                'Mỗi đợt lưu trú từ 1 đến 30 đêm. Chó cần có mũi vaccine bắt buộc còn hạn và được ghi nhận tại hệ thống PetCare mới được nhận; mũi tiêm ở nơi khác không được tính.',
                'Nhận và trả thú trong giờ mở cửa của chi nhánh, giờ trả quy định là 12:00, trả muộn hơn tính thêm một đêm. Thú cưng chỉ được giao lại sau khi hóa đơn lưu trú đã thanh toán.',
              ].join('\n'),
            },
            {
              heading: 'Thanh toán',
              body: [
                'Dịch vụ khám, tiêm phòng và thẩm mỹ được thực hiện trước, thanh toán sau tại quầy bằng tiền mặt hoặc chuyển khoản. Thuốc và sản phẩm chỉ được giao sau khi hóa đơn đã thanh toán.',
                'Thuốc kê đơn chỉ bán theo đơn của bác sĩ PetCare. Nếu thuốc tạm hết tại chi nhánh, bác sĩ sẽ hướng dẫn bạn mua ở nơi khác.',
              ].join('\n'),
            },
            {
              heading: 'Trách nhiệm và liên hệ',
              body: 'PetCare chịu trách nhiệm với thiệt hại trực tiếp do lỗi của nhân viên trong quá trình chăm sóc. Chúng tôi không chịu trách nhiệm với bệnh lý có sẵn chưa được khai báo hoặc sự cố bất khả kháng. Mọi thắc mắc xin liên hệ chi nhánh qua số điện thoại hiển thị trên trang chủ.',
            },
          ],
        },
        privacy: {
          lead: 'Chúng tôi thu thập những gì, dùng để làm gì, giữ trong bao lâu và bạn có quyền gì với dữ liệu của mình.',
          updatedOn: '30/10/2026',
          sections: [
            {
              heading: 'Dữ liệu chúng tôi thu thập',
              body: [
                'Thông tin bạn cung cấp: họ tên, email, số điện thoại, địa chỉ và hồ sơ thú cưng (giống, cân nặng, lịch tiêm, ghi chú sức khỏe).',
                'Thông tin phát sinh khi sử dụng dịch vụ: lịch hẹn, bệnh án, đơn thuốc, hóa đơn, nhật ký chăm sóc khi lưu trú.',
              ].join('\n'),
            },
            {
              heading: 'Mục đích sử dụng',
              body: [
                'Xử lý đặt lịch, khám chữa bệnh, thu tiền và gửi email xác nhận, mã OTP, nhắc lịch tiêm phòng, tái khám.',
                'Phục vụ chăm sóc đúng nhu cầu của từng bé và thống kê nội bộ để cải thiện dịch vụ.',
              ].join('\n'),
            },
            {
              heading: 'Bảo vệ dữ liệu',
              body: [
                'Mật khẩu được băm một chiều, kể cả quản trị viên cũng không đọc được. Kết nối tới hệ thống dùng HTTPS và phiên đăng nhập bị thu hồi khi bạn đăng xuất.',
                'Nhân viên chỉ xem được dữ liệu cần cho công việc của mình theo vai trò và chi nhánh. Ghi chú nội bộ của bác sĩ không hiển thị cho khách hàng.',
              ].join('\n'),
            },
            {
              heading: 'Quyền của bạn',
              body: 'Bạn có quyền xem, sửa thông tin cá nhân và hồ sơ thú cưng của mình, hoặc yêu cầu chúng tôi giải đáp về cách dữ liệu được sử dụng. Chúng tôi không lưu số căn cước và không bán dữ liệu cá nhân cho bên thứ ba.',
            },
          ],
        },
      },
      FAQ: {
        items: [
          { question: 'Tôi đặt lịch hẹn trực tuyến như thế nào?', answer: 'Đăng nhập, vào mục Đặt lịch, chọn bé cưng, chi nhánh, dịch vụ rồi chọn khung giờ còn trống. Lịch trực tuyến cần đặt trước ít nhất 24 giờ.' },
          { question: 'Tôi có đổi hoặc hủy lịch được không?', answer: 'Được. Bạn đổi giờ tối đa 3 lần mỗi lịch. Hủy khi còn dưới 12 giờ trước giờ hẹn được tính là hủy muộn, đủ 3 lần vi phạm bạn sẽ tạm không đặt được lịch trực tuyến.' },
          { question: 'Lần đầu đến khám cần mang theo gì?', answer: 'Bạn mang theo sổ tiêm hoặc thông tin các lần khám trước nếu có. Tiền sử tiêm ở nơi khác bác sĩ sẽ ghi chú trong bệnh án, còn mũi tiêm ghi nhận tại PetCare mới được tính khi đặt lưu trú.' },
          { question: 'Nhắc tiêm phòng và tái khám hoạt động ra sao?', answer: 'Hệ thống nhắc trước ngày tái chủng 7 ngày và trước ngày tái khám 3 ngày qua email và thông báo trong ứng dụng. Hồ sơ chưa có email sẽ được lễ tân gọi điện.' },
          { question: 'Thú cưng cần điều kiện gì để được lưu trú?', answer: 'Với chó cần có mũi vaccine bắt buộc còn hạn được ghi nhận tại PetCare. Bạn chọn loại chuồng theo loài và cân nặng, mỗi đợt từ 1 đến 30 đêm.' },
          { question: 'Tôi theo dõi bé khi gửi lưu trú bằng cách nào?', answer: 'Nhân viên chăm sóc ghi nhật ký mỗi ngày về ăn uống, vệ sinh và hoạt động. Bạn xem được ngay trong tài khoản, và sẽ được báo ngay nếu có dấu hiệu bất thường.' },
          { question: 'Phòng khám có nhận cấp cứu ngoài giờ không?', answer: 'Chi nhánh có bật nhận cấp cứu ngoài giờ sẽ hiển thị rõ trên trang Chi nhánh cùng số điện thoại. Hãy gọi trước để chúng tôi chuẩn bị đón bé.' },
          { question: 'Tôi thanh toán bằng hình thức nào?', answer: 'Thanh toán tại quầy bằng tiền mặt hoặc chuyển khoản sau khi dịch vụ hoàn tất. Thuốc và sản phẩm được giao sau khi hóa đơn đã thanh toán.' },
        ],
      },
    } satisfies Record<PageKey, unknown>,
  },

  /** Chỉ dùng khi chạy với `--with-feedback`: hai khách đăng ký tài khoản (OTP qua Mailpit) rồi gửi feedback. Email và SĐT không trùng hồ sơ quầy nào để khỏi bị BR-TK-19. */
  feedback: {
    password: 'Matkhau@2026',
    customers: [
      {
        email: 'minh.anh@khach.petcare.local',
        fullName: 'Trần Minh Anh',
        phone: '0932001122',
        topic: 'BRANCH_SERVICE',
        rating: 5,
        content: 'Bác sĩ khám rất kỹ và giải thích dễ hiểu. Bé nhà mình được tiêm phòng nhẹ nhàng, lễ tân nhắc lịch tái chủng đúng hẹn. Cảm ơn đội ngũ PetCare Tây Hồ.',
      },
      {
        email: 'thanh.huyen@khach.petcare.local',
        fullName: 'Lương Thanh Huyền',
        phone: '0932003344',
        topic: 'WEBSITE',
        rating: 4,
        content: 'Website dễ dùng, đặt lịch nhanh. Mong có thêm mục xem lại hóa đơn đã thanh toán và nhật ký chăm sóc khi gửi bé lưu trú ngay trên trang chủ.',
      },
    ] satisfies FeedbackSeed[],
  },
};
