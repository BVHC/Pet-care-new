import type { Allergen } from '../../domains/pets/types';

// AI (tầng 3) — docs/api/ai-v1.md, openapi/ai-v1.yaml (16 endpoint, UC90–UC94). Ngày 'YYYY-MM-DD' (giờ Việt Nam), thời điểm ISO có offset.

/** Kết quả của một lượt hỏi đáp; giao diện rẽ theo giá trị này. PERSONAL / NEED_PET_CHOICE chỉ ở `/me/ai/chat`, NEED_LOGIN chỉ ở `/public/ai/chat`. */
export type ChatResult =
  | 'ANSWERED'
  | 'OUT_OF_SCOPE'
  | 'MEDICAL_REFUSAL'
  | 'EMERGENCY'
  | 'UNAVAILABLE'
  | 'PERSONAL'
  | 'NEED_PET_CHOICE'
  | 'NEED_LOGIN';
/** Nguồn của câu trả lời (BR-AI-34). Vắng với OUT_OF_SCOPE, UNAVAILABLE và lời chào. Giao diện hiện nhãn ở ChatMessages (T93); giá trị lạ thì không nhãn. */
export type ChatSourceType = 'DATABASE' | 'KNOWLEDGE_BASE' | 'GENERAL_KNOWLEDGE' | 'KNOWLEDGE_BASE_AND_GENERAL' | 'SAFETY';
export type VaccinationStatus = 'NOT_YET_ELIGIBLE' | 'NOT_STARTED' | 'UP_TO_DATE' | 'DUE_SOON' | 'OVERDUE';
export type RecoGroup = 'GROOMING' | 'BOARDING' | 'PRODUCT';
export type ItemType = 'SERVICE' | 'PRODUCT';
export type DocumentSource = 'MANUAL' | 'CATALOG_PROTOCOL';
/** `SAFETY`: cấp cứu, sơ cứu, ngộ độc, an toàn trẻ em; `LIFESTYLE`: nhận nuôi, đi lại, nhiều thú, thú già (V59). */
export type DocumentTopic = 'CARE' | 'NUTRITION' | 'BEHAVIOR' | 'HYGIENE' | 'VACCINATION' | 'CLINIC_INFO' | 'SAFETY' | 'LIFESTYLE';
/** Mức rủi ro của nội dung tài liệu (V59); chưa dùng để lọc truy hồi. */
export type RiskLevel = 'LOW' | 'MODERATE' | 'HIGH';
export type DocumentSpecies = 'DOG' | 'CAT' | 'OTHER' | 'ALL';
/** FSM #13. */
export type DocumentStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';
export type IndexStatus = 'PENDING' | 'INDEXED' | 'FAILED';
export type ProfileSpecies = 'DOG' | 'CAT' | 'OTHER';

export const DOCUMENT_TOPICS: readonly DocumentTopic[] = ['CARE', 'NUTRITION', 'BEHAVIOR', 'HYGIENE', 'VACCINATION', 'CLINIC_INFO', 'SAFETY', 'LIFESTYLE'];
export const RISK_LEVELS: readonly RiskLevel[] = ['LOW', 'MODERATE', 'HIGH'];
export const DOCUMENT_SPECIES: readonly DocumentSpecies[] = ['DOG', 'CAT', 'OTHER', 'ALL'];
export const DOCUMENT_STATUSES: readonly DocumentStatus[] = ['DRAFT', 'PUBLISHED', 'ARCHIVED'];
export const RECO_GROUPS: readonly RecoGroup[] = ['GROOMING', 'BOARDING', 'PRODUCT'];
export const ITEM_TYPES: readonly ItemType[] = ['SERVICE', 'PRODUCT'];
export const PROFILE_SPECIES: readonly ProfileSpecies[] = ['DOG', 'CAT', 'OTHER'];

/** Giới hạn của hợp đồng (độ dài tối đa); `question` và `previousQuestions` là mặc định của [CFG] `ai.chat.*` (BR-AI-08). */
export const AI_LIMITS = {
  question: 500,
  previousQuestions: 3,
  title: 200,
  content: 20_000,
  sourceNote: 500,
  reviewerName: 100,
  breedKeyword: 100,
  recommendationLimit: { min: 1, max: 12 },
} as const;

/**
 * BR-AI-25: khung chatbot LUÔN hiện thông báo này khi còn chạy gói free của nhà cung cấp (hợp đồng không có trường cho nó).
 * Câu thứ hai là BR-AI-32 (phương án A, ADR-0135, 16/11/2026): khi công tắc `ai.chat.pet_context_enabled` bật, khách đăng nhập hỏi về
 * thú của mình thì thông tin cơ bản của thú đi kèm; công tắc tắt thì không có gì được gửi thêm, nên câu viết "có thể".
 */
export const AI_PROVIDER_NOTICE =
  'Câu hỏi được gửi tới nhà cung cấp AI (Google) và có thể được dùng để cải thiện sản phẩm; đừng nhập thông tin cá nhân (kể cả tên thú). ' +
  'Khi bạn đăng nhập và hỏi về thú của mình, thông tin cơ bản của thú (loài, giống, nhóm tuổi, cân nặng, tiêm phòng; không gồm tên) có thể được gửi kèm.';

// ─── Chatbot (#1, #2) ───

export interface ChatRequest {
  question: string;
  /** Tối đa 3 câu hỏi trước CỦA CHÍNH người dùng; không có chỗ cho câu trả lời của trợ lý (BR-AI-08). */
  previousQuestions?: string[] | null;
  /** Id thú cưng đang chọn / nhắc gần nhất trong phiên chat. */
  activePetId?: number | null;
}
export interface ChatProductCard {
  productId: number;
  name: string;
  price: number;
  imageUrl?: string | null;
  reason?: string | null;
}
export interface ChatActionLink {
  label: string;
  path: string;
}
export type RelatedProductRelation = 'CO_PURCHASE' | 'SIMILAR';
export interface RelatedProductItem {
  productId: number;
  name: string;
  price: number;
  unit?: string | null;
  imageUrl?: string | null;
  relationType: RelatedProductRelation;
  reason: string;
}
export interface ChatSource {
  documentId: number;
  title: string;
}
export interface EmergencyBranch {
  branchId: number;
  name: string;
  address: string;
  phone: string;
}
export interface PetChoice {
  petId: number;
  name: string;
}
export interface ChatResponse {
  result: ChatResult;
  /** Câu trả lời hoặc câu mẫu cố định. */
  answer: string;
  /** Tối đa 3 tài liệu; rỗng khi không ANSWERED. */
  sources: ChatSource[];
  /** Có với ANSWERED (BR-AI-05). */
  disclaimer?: string | null;
  /** true thì giao diện hiện nút đặt lịch khám (UC39). */
  bookingHint: boolean;
  /** Chỉ có với EMERGENCY (BR-AI-03). */
  emergencyBranches: EmergencyBranch[];
  /** Chỉ có với NEED_PET_CHOICE: giao diện cho chọn rồi gọi endpoint theo ý định (BR-AI-27). */
  pets: PetChoice[];
  /** Nguồn của câu trả lời (BR-AI-34), trường tùy chọn; không có với OUT_OF_SCOPE và UNAVAILABLE. */
  sourceType?: ChatSourceType | null;
  /** Thẻ sản phẩm gợi ý hoặc khớp giá sản phẩm. */
  recommendedProducts?: ChatProductCard[];
  /** Nút điều hướng theo ngữ cảnh trả lời. */
  actionLink?: ChatActionLink | null;
  /** Id thú vừa xác định để nhớ qua lượt hỏi kế tiếp. */
  resolvedPetId?: number | null;
  /** Ý định đang chờ chọn thú khi NEED_PET_CHOICE. */
  petChoiceIntent?: string | null;
}

// ─── Trợ lý theo thú (#3, #4) ───

export interface VaccinationItem {
  vaccineTypeId: number;
  vaccineName: string;
  status: VaccinationStatus;
  lastDoseNumber?: number | null;
  lastAdministeredOn?: string | null;
  nextDoseNumber?: number | null;
  nextDueDate?: string | null;
  /** Tuổi tối thiểu (tuần) của mũi 1, có với NOT_YET_ELIGIBLE / NOT_STARTED. */
  firstDoseFromAgeWeeks?: number | null;
}
export interface VaccinationSummary {
  petId: number;
  petName: string;
  items: VaccinationItem[];
  /** Câu hiển thị trong khung chat, sinh từ mẫu cố định, không qua LLM (BR-AI-11). */
  message: string;
  disclaimer: string;
}

export interface RecommendationQuery {
  /** Vắng = cả ba nhóm. */
  group?: RecoGroup;
  /** 1–12; vắng = `ai.reco.max_per_group` mỗi nhóm. */
  limit?: number;
}
export type ReasonCode =
  | 'GENERIC'
  | 'SPECIES_MATCH'
  | 'AGE_RANGE'
  | 'WEIGHT_RANGE'
  | 'BREED_MATCH'
  | 'KENNEL_MAX_WEIGHT'
  | 'SERVICE_DUE'
  | 'SERVICE_RECENT'
  | 'USED_OTHER_GROOMING'
  | 'STAYED_SAME_KENNEL'
  | 'STAYED_BEFORE'
  | 'PRODUCT_DUE'
  | 'SAME_CATEGORY'
  | 'CO_PURCHASE'
  | 'COHORT_POPULAR'
  | 'RECENTLY_POPULAR';
export interface ReasonRef {
  code: ReasonCode;
  params: Record<string, string>;
}
export interface RecoWeightsSnapshot {
  wA: number;
  wH: number;
  wP: number;
  wC?: number | null;
}
export interface RecommendedItem {
  group: RecoGroup;
  itemType: ItemType;
  itemId: number;
  name: string;
  /** VND; loại chuồng là giá theo đêm. */
  price: number;
  /** BR-CK-02: hiện "Từ X đ". */
  priceIsFrom: boolean;
  /** `đêm` với BOARDING. */
  priceUnit?: string | null;
  imageUrl?: string | null;
  /** 0–100 (BR-AI-21). */
  score: number;
  /** Sinh từ mẫu, không dùng LLM (BR-AI-22). */
  reasons: string[];
  /** Mã lý do có cấu trúc (BR-AI-37). */
  reasonCodes: ReasonRef[];
}
export type SafetyNoteCode = 'ALLERGEN_MATCH' | 'INGREDIENTS_UNKNOWN' | 'NO_ALLERGY_DECLARED';
export interface SafetyNote {
  code: SafetyNoteCode;
  count: number;
  params: Record<string, string>;
  text: string;
}
export type CareReminderType = 'VACCINE_OVERDUE' | 'FOLLOW_UP_DUE' | 'VACCINE_DUE_SOON' | 'BIRTHDAY_SOON';
export type CareReminderUrgency = 'HIGH' | 'MEDIUM' | 'LOW';
export interface CareReminder {
  type: CareReminderType;
  urgency: CareReminderUrgency;
  title: string;
  dueDate?: string | null;
  actionPath: string;
  actionLabel: string;
  params: Record<string, string>;
}
export interface RecommendationResponse {
  petId: number;
  generatedAt: string;
  /** Phiên bản thuật toán, vd reco-v2.0 (BR-AI-37). */
  algorithmVersion: string;
  /** Trọng số hiệu lực lúc tính (BR-AI-37). */
  weights: RecoWeightsSnapshot;
  /** Sắp theo nhóm rồi điểm giảm dần. */
  items: RecommendedItem[];
  /** Chỉ khi có nhóm PRODUCT (BR-AI-36). */
  safetyNotes: SafetyNote[];
  /** Nhắc chăm sóc đúng thời điểm, không điểm, không cache (BR-AI-39). */
  reminders: CareReminder[];
}

// ─── Tri thức (#5–#11) ───

export interface AiDocumentQuery {
  status?: DocumentStatus;
  topic?: DocumentTopic;
  species?: DocumentSpecies;
  /** true = chỉ tài liệu đồng bộ từ bài viết (external_id ARTICLE-…), false = chỉ tài liệu không từ bài viết; vắng = tất cả. */
  fromArticle?: boolean;
  /** Tìm theo tiêu đề. */
  q?: string;
  page?: number;
  size?: number;
}
export interface AiDocumentSummary {
  documentId: number;
  sourceType: DocumentSource;
  title: string;
  topic: DocumentTopic;
  species: DocumentSpecies;
  status: DocumentStatus;
  version: number;
  indexStatus: IndexStatus;
  updatedAt: string;
  /** Khóa nguồn ngoài: ARTICLE-<id> với tài liệu đồng bộ từ bài viết, FILE-<16 hex đầu của SHA-256 của file>-<n> với tài liệu nạp từ file (BR-AI-30), null với tài liệu soạn tay và phác đồ. */
  externalId?: string | null;
  /** Mức rủi ro của nội dung; null với tài liệu không nêu. */
  riskLevel?: RiskLevel | null;
}
export interface AiDocument extends AiDocumentSummary {
  /** Markdown ≤ 20 000 ký tự. */
  content: string;
  /** Lớp 1 — nguồn (BR-AI-14). */
  sourceNote?: string | null;
  /** Lớp 2 — bác sĩ thú y rà soát. */
  reviewerName?: string | null;
  /** Ngày rà soát. */
  reviewedOn?: string | null;
  /** 0 = chưa nạp. */
  indexedVersion: number;
  indexError?: string | null;
  chunkCount: number;
  publishedAt?: string | null;
}
export interface CreateAiDocumentRequest {
  title: string;
  topic: DocumentTopic;
  species: DocumentSpecies;
  content: string;
  sourceNote?: string | null;
  reviewerName?: string | null;
  reviewedOn?: string | null;
  /** Bỏ trống = không nêu. */
  riskLevel?: RiskLevel | null;
}
/** PATCH: trường vắng = giữ nguyên; `riskLevel` đã đặt thì chỉ đổi sang mức khác, không xóa được về trống. */
export type UpdateAiDocumentRequest = Partial<CreateAiDocumentRequest>;

/** #14 nạp file (BR-AI-29): file gửi base64 trong JSON. Phần mở rộng FE kiểm sớm; trần cỡ là [CFG] `ai.ingest.max_file_kb` nên chỉ BE biết, FE hiện lỗi 400 của BE. */
export const AI_IMPORT_EXTENSIONS = ['md', 'txt', 'docx', 'pdf'];
export interface ImportAiDocumentRequest {
  fileName: string;
  contentBase64: string;
  topic: DocumentTopic;
  species: DocumentSpecies;
  sourceNote?: string | null;
}
export interface ImportAiDocumentResponse {
  fileKind: string;
  documents: AiDocument[];
}

// ─── Hồ sơ gợi ý (#12, #13) ───

export interface ItemProfileQuery {
  itemType?: ItemType;
  /** true = chỉ mục chưa có hồ sơ. */
  missingOnly?: boolean;
  /** Tìm theo tên. */
  q?: string;
  page?: number;
  size?: number;
}
export interface ItemProfile {
  /** Vắng = mọi loài. */
  species?: ProfileSpecies | null;
  minAgeWeeks?: number | null;
  maxAgeWeeks?: number | null;
  minWeightKg?: number | null;
  maxWeightKg?: number | null;
  /** Từ khóa giống viết thường không dấu; rỗng = mọi giống. */
  breedKeywords: string[];
  /** Chu kỳ dùng lại (ngày); vắng = mặc định [CFG]. */
  repeatIntervalDays?: number | null;
  /** Vắng = chưa biết; false = không phải đồ ăn (dầu gội, đồ chơi). */
  edible?: boolean | null;
  /** Đã xác minh thành phần; vắng = false. */
  ingredientsVerified?: boolean | null;
  /** Dị nguyên có trong sản phẩm (BR-AI-36); vắng = rỗng. */
  ingredientTags?: Allergen[] | null;
}
export interface ItemProfileRow {
  itemType: ItemType;
  itemId: number;
  name: string;
  group: RecoGroup;
  hasProfile: boolean;
  profile?: ItemProfile | null;
}

// ─── Sự kiện & thống kê gợi ý (#15, #16, BR-AI-38) ───

export const RECO_EVENT_TYPES = ['SHOWN', 'CLICKED', 'DISMISSED', 'ADDED_TO_CART'] as const;
export type RecoEventType = (typeof RECO_EVENT_TYPES)[number];

export interface RecoEventInput {
  eventType: RecoEventType;
  group: RecoGroup;
  itemType: ItemType;
  itemId: number;
  score?: number | null;
  reasonCodes?: ReasonRef[] | null;
}

export interface RecordRecoEventsRequest {
  petId: number;
  algorithmVersion: string;
  weights?: RecoWeightsSnapshot | null;
  events: RecoEventInput[];
}

export interface RecoStatsRow {
  group: RecoGroup;
  algorithmVersion: string;
  shown: number;
  clicked: number;
  dismissed: number;
  addedToCart: number;
  ctr: number;
  dismissRate: number;
  addToCartRate: number;
}

export interface RecoStatsResponse {
  days: number;
  from: string;
  to: string;
  rows: RecoStatsRow[];
}
