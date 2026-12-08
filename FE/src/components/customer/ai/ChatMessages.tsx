import {
  AlertTriangle,
  BookOpen,
  Calendar,
  ChevronRight,
  Database,
  Lightbulb,
  LogIn,
  Package,
  Phone,
  WifiOff,
  type LucideIcon,
} from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { plainMessage, toApiError } from '../../../shared/api/api-error'
import { useRecommendations, useVaccinationSummary } from '../../../shared/hooks/useAi'
import type { ChatActionLink, ChatProductCard, ChatResponse, PetChoice } from '../../../shared/types/ai'
import type { ChatEntry } from './useChat'

// UC90, UC91: giao diện rẽ theo `result` của ChatResponse (07 §10). Câu trả lời là chữ thuần (whitespace-pre-line), không render HTML.

const BUBBLE = 'max-w-[88%] rounded-2xl px-3.5 py-2.5 shadow-sm whitespace-pre-line leading-relaxed'
const BOT = `${BUBBLE} bg-white text-(--color-text-primary) border border-stone-200/80 rounded-bl-xs`
const CTA =
  'inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-accent text-white text-[11px] font-semibold hover:bg-accent-hover transition-colors shadow-xs'

const VND_FMT = new Intl.NumberFormat('vi-VN')
const formatVnd = (price: number) => `${VND_FMT.format(price)} ₫`

/**
 * BR-AI-34: nhãn nguồn dưới câu trả lời. Không nhãn nào ngụ ý "đã được bác sĩ duyệt" (người rà soát của kho demo là giả định, Q2).
 * SAFETY, vắng và giá trị BE thêm sau này thì không nhãn (không nổ).
 */
function sourceBadge(type: ChatResponse['sourceType']): { Icon: LucideIcon; text: string; tone?: string } | null {
  switch (type) {
    case 'DATABASE':
      return { Icon: Database, text: 'Từ dữ liệu của phòng khám' }
    case 'KNOWLEDGE_BASE':
      return { Icon: BookOpen, text: 'Theo tài liệu của phòng khám' }
    case 'GENERAL_KNOWLEDGE':
      return { Icon: Lightbulb, text: 'Kiến thức tham khảo chung, không phải tài liệu của phòng khám', tone: 'text-amber-700' }
    case 'KNOWLEDGE_BASE_AND_GENERAL':
      return { Icon: BookOpen, text: 'Theo tài liệu của phòng khám, có bổ sung kiến thức chung' }
    default:
      return null
  }
}

/** Chân bong bóng: nhãn nguồn (ANSWERED, PERSONAL), danh sách nguồn và lời nhắc (ANSWERED) dồn một khối, một đường kẻ. */
function SourceFooter({ r }: { r: ChatResponse }) {
  const answered = r.result === 'ANSWERED'
  const badge = answered || r.result === 'PERSONAL' ? sourceBadge(r.sourceType) : null
  const sources = answered && r.sources.length > 0 ? r.sources.map((s) => s.title).join('; ') : null
  const disclaimer = answered ? r.disclaimer : null
  if (!badge && !sources && !disclaimer) return null
  return (
    <div className="mt-2 space-y-1 border-t border-stone-100 pt-1.5 text-[11px] text-stone-500">
      {badge && (
        <p className={badge.tone}>
          <badge.Icon size={11} className="mr-1 inline align-[-1px]" aria-hidden />
          {badge.text}
        </p>
      )}
      {/* BR-AI-05: BE trả 3 tài liệu truy hồi gần câu hỏi nhất, không phải tài liệu mô hình đã dùng; nên gọi là "liên quan", không gọi là "nguồn". */}
      {sources && <p>Tài liệu liên quan: {sources}</p>}
      {disclaimer && <p className="italic">{disclaimer}</p>}
    </div>
  )
}

function BookingButton() {
  return (
    <div className="mt-2.5 flex justify-end border-t border-stone-100 pt-2">
      <Link to="/booking" className={CTA}>
        <Calendar size={12} aria-hidden />
        Đặt lịch khám
        <ChevronRight size={12} aria-hidden />
      </Link>
    </div>
  )
}

function ActionLinkButton({ actionLink }: { actionLink: ChatActionLink }) {
  return (
    <div className="mt-2.5 flex justify-end border-t border-stone-100 pt-2">
      <Link to={actionLink.path} className={CTA}>
        {actionLink.label}
        <ChevronRight size={12} aria-hidden />
      </Link>
    </div>
  )
}

function LoginButton() {
  const { pathname } = useLocation()
  return (
    <div className="mt-2.5 flex justify-end border-t border-stone-100 pt-2">
      <Link to="/auth/login" state={{ from: pathname }} className={CTA}>
        <LogIn size={12} aria-hidden />
        Đăng nhập
      </Link>
    </div>
  )
}

function ProductCards({ products }: { products: ChatProductCard[] }) {
  return (
    <div className="mt-2.5 space-y-1.5 border-t border-stone-100 pt-2">
      {products.map((p) => (
        <Link
          key={p.productId}
          to={`/shop/${p.productId}`}
          className="flex items-center gap-2.5 rounded-xl border border-stone-200/80 bg-[#fdfbf9] p-2 transition-colors hover:border-accent/40 hover:bg-amber-50/40"
        >
          {p.imageUrl ? (
            <img src={p.imageUrl} alt={p.name} className="h-10 w-10 shrink-0 rounded-lg object-cover border border-stone-100" />
          ) : (
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-stone-100 text-stone-400">
              <Package size={16} aria-hidden />
            </div>
          )}
          <div className="min-w-0 flex-1">
            <p className="truncate text-[11.5px] font-semibold text-(--color-text-primary)">{p.name}</p>
            <p className="text-[11px] font-bold text-accent">{formatVnd(p.price)}</p>
            {p.reason && <p className="truncate text-[10px] text-stone-500">{p.reason}</p>}
          </div>
          <ChevronRight size={14} className="shrink-0 text-stone-400" aria-hidden />
        </Link>
      ))}
    </div>
  )
}

function PetButtons({
  pets,
  intent,
  onChoose,
}: {
  pets: PetChoice[]
  intent?: string | null
  onChoose: (pet: PetChoice, intent?: string | null) => void
}) {
  return (
    <div className="mt-2.5 flex flex-wrap gap-1.5 border-t border-stone-100 pt-2">
      {pets.map((pet) => (
        <button
          key={pet.petId}
          type="button"
          onClick={() => (intent ? onChoose(pet, intent) : onChoose(pet))}
          className="rounded-full border border-stone-200 bg-white px-3 py-1 text-[11px] font-semibold text-stone-700 transition-colors hover:bg-accent hover:text-white"
        >
          {pet.name}
        </button>
      ))}
    </div>
  )
}

/** Một lượt trả lời của trợ lý: nhánh theo `result`; nút đặt lịch theo `bookingHint`. */
function ResponseView({
  response: r,
  onChoosePet,
}: {
  response: ChatResponse
  onChoosePet: (pet: PetChoice, intent?: string | null) => void
}) {
  if (r.result === 'EMERGENCY') {
    return (
      <div role="alert" className={`${BUBBLE} border-2 border-red-300 bg-red-50 text-red-900 rounded-bl-xs`}>
        <p className="mb-1.5 flex items-center gap-1.5 border-b border-red-200 pb-1.5 font-bold text-red-700">
          <AlertTriangle size={14} className="shrink-0" aria-hidden />
          TÌNH HUỐNG KHẨN CẤP
        </p>
        <p>{r.answer}</p>
        {r.emergencyBranches.length > 0 && (
          <ul className="mt-2 space-y-1.5">
            {r.emergencyBranches.map((b) => (
              <li key={b.branchId} className="rounded-lg bg-white/80 px-2.5 py-1.5">
                <p className="font-semibold">{b.name}</p>
                <p className="text-[11px]">{b.address}</p>
                <a href={`tel:${b.phone}`} className="mt-0.5 inline-flex items-center gap-1 font-bold text-red-700 underline">
                  <Phone size={11} aria-hidden />
                  {b.phone}
                </a>
              </li>
            ))}
          </ul>
        )}
        {r.bookingHint && <BookingButton />}
      </div>
    )
  }
  return (
    <div className={r.result === 'UNAVAILABLE' ? `${BOT} border-amber-200 bg-amber-50` : BOT}>
      {r.result === 'UNAVAILABLE' && (
        <p className="mb-1 flex items-center gap-1.5 font-semibold text-amber-700">
          <WifiOff size={13} aria-hidden /> Trợ lý đang bận
        </p>
      )}
      {/* BE dùng MEDICAL_REFUSAL cho hai việc (chẩn đoán / liều thuốc, và hồ sơ bệnh án): tiêu đề phải đúng cho cả hai, lý do cụ thể nằm trong `answer`. */}
      {r.result === 'MEDICAL_REFUSAL' && <p className="mb-1 font-semibold text-stone-500">Mình không thể hỗ trợ nội dung này</p>}
      <p>{r.answer}</p>
      {r.recommendedProducts && r.recommendedProducts.length > 0 && <ProductCards products={r.recommendedProducts} />}
      <SourceFooter r={r} />
      {r.result === 'NEED_PET_CHOICE' && <PetButtons pets={r.pets} intent={r.petChoiceIntent} onChoose={onChoosePet} />}
      {r.result === 'NEED_LOGIN' && <LoginButton />}
      {r.actionLink && <ActionLinkButton actionLink={r.actionLink} />}
      {r.bookingHint && <BookingButton />}
    </div>
  )
}

/** UC91 #3: lịch tiêm tất định của thú, không qua LLM. */
function VaccinationCard({ pet }: { pet: PetChoice }) {
  const q = useVaccinationSummary(pet.petId)
  if (q.isError) {
    return (
      <div role="alert" className={BOT}>
        <p>{plainMessage(toApiError(q.error))}</p>
        <button type="button" onClick={() => void q.refetch()} className={`${CTA} mt-2`}>
          Thử lại
        </button>
      </div>
    )
  }
  if (!q.data) return <div className={BOT}>Đang tra lịch tiêm của {pet.name}…</div>
  return (
    <div className={BOT}>
      {/* `message` đã liệt kê từng loại vaccine theo mẫu cố định (BR-AI-11): hiện nguyên văn, không dựng lại từ `items`. */}
      <p>{q.data.message}</p>
      <p className="mt-2 text-[11px] italic text-stone-500">{q.data.disclaimer}</p>
    </div>
  )
}

/** UC92 #4: gợi ý sản phẩm theo hồ sơ thú, tải khi chọn thú từ NEED_PET_CHOICE. */
function RecommendationCard({ pet }: { pet: PetChoice }) {
  const q = useRecommendations(pet.petId, { group: 'PRODUCT', limit: 4 })
  if (q.isError) {
    return (
      <div role="alert" className={BOT}>
        <p>{plainMessage(toApiError(q.error))}</p>
        <button type="button" onClick={() => void q.refetch()} className={`${CTA} mt-2`}>
          Thử lại
        </button>
      </div>
    )
  }
  if (!q.data) return <div className={BOT}>Đang tìm sản phẩm phù hợp cho {pet.name}…</div>
  const cards: ChatProductCard[] = q.data.items.map((item) => ({
    productId: item.itemId,
    name: item.name,
    price: item.price,
    imageUrl: item.imageUrl,
    reason: item.reasons?.[0] ?? null,
  }))
  const allergenNote = q.data.safetyNotes.find((n) => n.code === 'ALLERGEN_MATCH')?.text
  if (cards.length === 0) {
    return (
      <div className={BOT}>
        <p>Hiện chưa có sản phẩm phù hợp còn hàng cho {pet.name}. Bạn có thể xem thêm tại cửa hàng PetCare.</p>
        <ActionLinkButton actionLink={{ label: 'Xem cửa hàng', path: '/shop' }} />
      </div>
    )
  }
  return (
    <div className={BOT}>
      <p>Gợi ý sản phẩm phù hợp cho {pet.name}:</p>
      <ProductCards products={cards} />
      {allergenNote && <p className="mt-2 text-[11px] text-amber-700">Lưu ý an toàn: {allergenNote}</p>}
      <div className="mt-2 space-y-1 border-t border-stone-100 pt-1.5 text-[11px] text-stone-500">
        <p>
          <Database size={11} className="mr-1 inline align-[-1px]" aria-hidden />
          Từ dữ liệu của phòng khám
        </p>
      </div>
      <ActionLinkButton actionLink={{ label: 'Xem tất cả gợi ý', path: '/recommend' }} />
    </div>
  )
}

export function ChatEntryView({
  entry,
  onChoosePet,
}: {
  entry: ChatEntry
  onChoosePet: (pet: PetChoice, intent?: string | null) => void
}) {
  const isUser = entry.from === 'user'
  return (
    <div className={`flex flex-col ${isUser ? 'items-end' : 'items-start'}`}>
      {entry.from === 'user' ? (
        <div className={`${BUBBLE} bg-accent text-white rounded-br-xs`}>{entry.text}</div>
      ) : 'note' in entry ? (
        <div className={BOT}>{entry.note}</div>
      ) : 'error' in entry ? (
        <div role="alert" className={`${BUBBLE} border border-red-200 bg-red-50 text-red-700 rounded-bl-xs`}>
          {entry.error}
        </div>
      ) : 'vaccinationOf' in entry ? (
        <VaccinationCard pet={entry.vaccinationOf} />
      ) : 'recommendationsOf' in entry ? (
        <RecommendationCard pet={entry.recommendationsOf} />
      ) : (
        <ResponseView response={entry.response} onChoosePet={onChoosePet} />
      )}
    </div>
  )
}
