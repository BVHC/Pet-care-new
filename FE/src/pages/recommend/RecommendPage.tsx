import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { Cake, ChevronRight, EyeOff, Heart, Info, PawPrint, Plus, Sparkles, Stethoscope, Syringe } from 'lucide-react'
import { PetAvatar } from '../../components/customer/pets/pet-presentation'
import { useMyPets } from '../../domains/pets/hooks/useCustomerPet'
import { SPECIES_LABEL } from '../../domains/pets/labels'
import type { PetResponse } from '../../domains/pets/types'
import { aiApi } from '../../shared/api/ai.api'
import { plainMessage, toApiError } from '../../shared/api/api-error'
import { useRecommendations } from '../../shared/hooks/useAi'
import { useAccount } from '../../shared/stores/session.store'
import type { CareReminder, RecoGroup, RecommendedItem } from '../../shared/types/ai'
import { serviceImage } from '../../shared/utils/service-image'
import { vnDate } from '../../shared/utils/vn-time'
import styles from './RecommendPage.module.css'

// UC92: gợi ý dịch vụ / sản phẩm theo thú (GET /me/ai/pets/{petId}/recommendations). Chỉ khách hàng; lý do sinh từ mẫu, không qua LLM (BR-AI-22).

const vnd = new Intl.NumberFormat('vi-VN')
const GROUPS: { key: RecoGroup; title: string; cta: string; to: (i: RecommendedItem, petId: number, algo: string) => string }[] = [
  { key: 'GROOMING', title: 'Dịch vụ thẩm mỹ', cta: 'Đặt lịch', to: () => '/booking' },
  { key: 'BOARDING', title: 'Lưu trú', cta: 'Xem lưu trú', to: () => '/hotel' },
  {
    key: 'PRODUCT',
    title: 'Sản phẩm',
    cta: 'Xem sản phẩm',
    to: (i, petId, algo) => `/shop/${i.itemId}?from=reco&petId=${petId}&algo=${encodeURIComponent(algo)}`,
  },
]
const BTN = 'mt-4 inline-flex rounded-full bg-accent px-6 py-2.5 text-[13px] font-bold text-white transition-colors hover:bg-(--color-accent-hover)'

/** Giá theo BR-CK-02: "Từ X đ"; loại chuồng thêm đơn vị `/ đêm`. */
const priceLabel = (i: RecommendedItem) => `${i.priceIsFrom ? 'Từ ' : ''}${vnd.format(i.price)} đ${i.priceUnit ? ` / ${i.priceUnit}` : ''}`

/** Tuổi từ ngày sinh: dưới 2 năm tính theo tháng. */
function ageLabel(pet: PetResponse): string | null {
  if (!pet.birthDate) return null
  const [by, bm, bd] = pet.birthDate.split('-').map(Number)
  const [ty, tm, td] = vnDate().split('-').map(Number)
  const months = (ty - by) * 12 + (tm - bm) - (td < bd ? 1 : 0)
  if (months < 0) return null
  const text = months < 24 ? `${months} tháng` : `${Math.floor(months / 12)} tuổi`
  return pet.birthDateEstimated ? `khoảng ${text}` : text
}

const URGENCY_CARD: Record<CareReminder['urgency'], string> = {
  HIGH: 'border-amber-300 bg-amber-50/70',
  MEDIUM: 'border-(--border-subtle) bg-(--color-surface-1)',
  LOW: 'border-(--border-subtle) bg-(--color-surface-1)',
}

function ReminderIcon({ type }: { type: CareReminder['type'] }) {
  if (type === 'FOLLOW_UP_DUE') return <Stethoscope size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
  if (type === 'BIRTHDAY_SOON') return <Cake size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
  return <Syringe size={16} className="mt-0.5 shrink-0 text-amber-700" aria-hidden />
}

function RemindersSection({ reminders }: { reminders: CareReminder[] }) {
  if (reminders.length === 0) return null
  return (
    <section aria-label="Nhắc chăm sóc" className="space-y-2">
      <h2 className="font-friendly text-[16px] font-extrabold text-(--color-text-primary)">Nhắc chăm sóc</h2>
      <ul className="space-y-2">
        {reminders.map((r, idx) => (
          <li
            key={`${r.type}-${r.dueDate ?? idx}-${r.title}`}
            className={`flex flex-wrap items-center justify-between gap-3 rounded-lg border px-3.5 py-2.5 text-[13px] ${URGENCY_CARD[r.urgency]}`}
          >
            <div className="flex items-start gap-2 text-(--color-text-primary)">
              <ReminderIcon type={r.type} />
              <span className="font-medium">{r.title}</span>
            </div>
            <Link to={r.actionPath} className="text-[12.5px] font-bold text-accent underline-offset-4 hover:underline">
              {r.actionLabel} →
            </Link>
          </li>
        ))}
      </ul>
    </section>
  )
}

function EmptyBox({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div className={styles.empty}>
      <Sparkles size={40} strokeWidth={1.5} className="text-(--color-border-strong)" aria-hidden />
      <h2 className={styles.emptyTitle}>{title}</h2>
      <div className={styles.emptyDesc}>{children}</div>
    </div>
  )
}

function ItemCard({
  item,
  cta,
  to,
  onClickCta,
  onDismiss,
  dismissing,
}: {
  item: RecommendedItem
  cta: string
  to: string
  onClickCta: () => void
  onDismiss: () => void
  dismissing: boolean
}) {
  const image = item.imageUrl ?? serviceImage(item.name, item.group)
  return (
    <li className={styles.card}>
      <div className={styles.cardMedia}>
        {image ? (
          <img src={image} alt="" loading="lazy" />
        ) : (
          <div aria-hidden className="flex h-full items-center justify-center bg-(--color-surface-2) text-(--text-tertiary)">
            <PawPrint className="h-10 w-10" />
          </div>
        )}
        <span className={styles.cardBadge}>Phù hợp {Math.round(item.score)}%</span>
      </div>
      <div className={styles.cardBody}>
        <h3 className={styles.cardName}>{item.name}</h3>
        <ul className="mb-2 list-disc space-y-0.5 pl-4 text-[12px] text-(--color-text-secondary)">
          {item.reasons.map((r) => (
            <li key={r}>{r}</li>
          ))}
        </ul>
        <div className={styles.cardFooter}>
          <span className={styles.cardPrice}>{priceLabel(item)}</span>
        </div>
        <div className="mt-2 flex items-center justify-between gap-3">
          <Link to={to} onClick={onClickCta} className="text-[12.5px] font-bold text-accent underline-offset-4 hover:underline">
            {cta} →
          </Link>
          <button
            type="button"
            onClick={onDismiss}
            disabled={dismissing}
            className="inline-flex items-center gap-1 text-[12px] font-medium text-(--color-text-secondary) transition-colors hover:text-(--color-text-primary) disabled:opacity-50"
          >
            <EyeOff size={13} aria-hidden />
            Không phù hợp
          </button>
        </div>
      </div>
    </li>
  )
}

function Recommendations({ pet }: { pet: PetResponse }) {
  const q = useRecommendations(pet.petId)
  const queryClient = useQueryClient()
  const shownKeyRef = useRef<string | null>(null)
  const [dismissingKey, setDismissingKey] = useState<string | null>(null)

  useEffect(() => {
    if (!q.data || q.data.items.length === 0) return
    const batchKey = `${pet.petId}:${q.data.generatedAt}:${q.data.items.map((i) => `${i.itemType}-${i.itemId}`).join(',')}`
    if (shownKeyRef.current === batchKey) return
    shownKeyRef.current = batchKey
    const events = q.data.items.slice(0, 18).map((i) => ({
      eventType: 'SHOWN' as const,
      group: i.group,
      itemType: i.itemType,
      itemId: i.itemId,
      score: i.score,
      reasonCodes: i.reasonCodes,
    }))
    void aiApi
      .recordRecoEvents({
        petId: pet.petId,
        algorithmVersion: q.data.algorithmVersion,
        weights: q.data.weights,
        events,
      })
      .catch(() => {})
  }, [pet.petId, q.data])

  if (q.isError) {
    return (
      <EmptyBox title="Chưa tải được gợi ý">
        <p role="alert">{plainMessage(toApiError(q.error))}</p>
        <button type="button" className={BTN} onClick={() => void q.refetch()}>
          Thử lại
        </button>
      </EmptyBox>
    )
  }
  if (!q.data) return <p role="status" className="py-10 text-center text-(--color-text-secondary)">Đang tính gợi ý cho {pet.name}…</p>
  const data = q.data
  const recordSingle = (eventType: 'CLICKED' | 'DISMISSED', item: RecommendedItem) =>
    aiApi.recordRecoEvents({
      petId: pet.petId,
      algorithmVersion: data.algorithmVersion,
      weights: data.weights,
      events: [
        {
          eventType,
          group: item.group,
          itemType: item.itemType,
          itemId: item.itemId,
          score: item.score,
          reasonCodes: item.reasonCodes,
        },
      ],
    })
  const handleDismiss = async (item: RecommendedItem) => {
    const key = `${item.itemType}-${item.itemId}`
    setDismissingKey(key)
    try {
      await recordSingle('DISMISSED', item)
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['ai', 'recommendations', pet.petId] }),
        queryClient.invalidateQueries({ queryKey: ['ai', 'reco-stats'] }),
      ])
    } catch {
      // Giữ danh sách nếu gửi phản hồi thất bại.
    } finally {
      setDismissingKey(null)
    }
  }
  const notes = data.safetyNotes.length > 0 && (
    <div className="space-y-2">
      {data.safetyNotes.map((n) => (
        <div
          key={n.code}
          role="note"
          className="flex items-start gap-2 rounded-lg border border-(--border-subtle) bg-(--color-surface-1) px-3.5 py-2.5 text-[13px] text-(--color-text-secondary)"
        >
          <Info size={16} className="mt-0.5 shrink-0 text-(--text-tertiary)" aria-hidden />
          <span>{n.text}</span>
        </div>
      ))}
    </div>
  )
  if (data.items.length === 0 && data.reminders.length === 0) {
    return (
      <div className="space-y-6">
        {notes}
        <EmptyBox title={`Chưa có gợi ý phù hợp cho ${pet.name}`}>Khi có thêm dịch vụ và sản phẩm phù hợp, gợi ý sẽ hiện ở đây.</EmptyBox>
      </div>
    )
  }
  return (
    <div className="space-y-8">
      <RemindersSection reminders={data.reminders} />
      {notes}
      {data.items.length === 0 && (
        <EmptyBox title={`Chưa có gợi ý phù hợp cho ${pet.name}`}>Khi có thêm dịch vụ và sản phẩm phù hợp, gợi ý sẽ hiện ở đây.</EmptyBox>
      )}
      {GROUPS.map((g) => {
        const items = data.items.filter((i) => i.group === g.key)
        return (
          items.length > 0 && (
            <section key={g.key} aria-labelledby={`reco-${g.key}`}>
              <h2 id={`reco-${g.key}`} className="mb-3 font-friendly text-[18px] font-extrabold text-(--color-text-primary)">
                {g.title}
              </h2>
              <ul className={styles.grid}>
                {items.map((i) => {
                  const key = `${i.itemType}-${i.itemId}`
                  return (
                    <ItemCard
                      key={key}
                      item={i}
                      cta={g.cta}
                      to={g.to(i, pet.petId, data.algorithmVersion)}
                      onClickCta={() => void recordSingle('CLICKED', i).catch(() => {})}
                      onDismiss={() => void handleDismiss(i)}
                      dismissing={dismissingKey === key}
                    />
                  )
                })}
              </ul>
            </section>
          )
        )
      })}
    </div>
  )
}

function CustomerArea() {
  const petsQuery = useMyPets()
  // Khách chờ liên kết hồ sơ (BR-TK-19) nhận lỗi 400 ở /me/pets: coi như chưa có thú, như mock AI.
  const pets = (petsQuery.data ?? []).filter((p) => !p.deceasedOn)
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const selected = pets.find((p) => p.petId === selectedId) ?? pets[0] ?? null

  if (petsQuery.isLoading) return <p role="status" className="py-20 text-center text-(--color-text-secondary)">Đang tải thú cưng…</p>
  if (!selected) {
    return (
      <div className="mx-auto max-w-[1280px] px-5 sm:px-8">
        <EmptyBox title="Bạn chưa có thú cưng nào">
          <p>Thêm thú cưng của bạn để nhận gợi ý dịch vụ và sản phẩm phù hợp với loài, tuổi và cân nặng.</p>
          <Link to="/pets" className={BTN}>
            Thêm thú cưng
          </Link>
        </EmptyBox>
      </div>
    )
  }
  const age = ageLabel(selected)
  return (
    <div className={`${styles.page} mx-auto max-w-[1280px] px-0`}>
      <aside className={styles.sidebar} aria-label="Thú cưng của bạn">
        <div className={styles.sidebarHead}>
          <span className={styles.sidebarTitle}>
            <Heart size={14} aria-hidden />
            Thú cưng của bạn
          </span>
          <Link to="/pets" className="text-[11.5px] font-semibold text-accent underline-offset-4 hover:underline">
            Quản lý
          </Link>
        </div>
        <div className={styles.sidebarList}>
          {pets.map((pet) => (
            <button
              key={pet.petId}
              type="button"
              aria-pressed={pet.petId === selected.petId}
              onClick={() => setSelectedId(pet.petId)}
              className={`${styles.petItem} ${pet.petId === selected.petId ? styles.petItemActive : ''}`}
            >
              <PetAvatar pet={pet} />
              <div className={styles.petInfo}>
                <div className={styles.petName}>{pet.name}</div>
                <div className={styles.petMeta}>{[SPECIES_LABEL[pet.species], pet.breed].filter(Boolean).join(' · ')}</div>
              </div>
              <span className={styles.petDot} aria-hidden />
            </button>
          ))}
          <Link to="/pets" className={styles.addPetBtn}>
            <Plus size={15} aria-hidden />
            Thêm thú cưng
          </Link>
        </div>
      </aside>

      <div className={styles.featured}>
        <div className={styles.featuredInner}>
          <PetAvatar pet={selected} size="lg" />
          <div>
            <h1 className={styles.featuredName}>Gợi ý cho {selected.name}</h1>
            <div className={styles.featuredTags}>
              <span className={styles.featuredTag}>{SPECIES_LABEL[selected.species]}</span>
              {selected.breed && <span className={styles.featuredTag}>{selected.breed}</span>}
              {age && <span className={styles.featuredTag}>{age}</span>}
              {selected.currentWeightKg != null && <span className={styles.featuredTag}>{selected.currentWeightKg} kg</span>}
            </div>
          </div>
        </div>
      </div>

      <div className={styles.main}>
        <Recommendations key={selected.petId} pet={selected} />
      </div>
    </div>
  )
}

export function RecommendPage() {
  const account = useAccount()
  return (
    <div className="bg-(--color-surface-page) pb-24">
      <div className="mx-auto max-w-[1280px] px-5 py-4 sm:px-8">
        <nav aria-label="Đường dẫn" className="flex items-center gap-1.5 text-[12.5px] text-(--color-text-secondary)">
          <Link to="/" className="underline-offset-4 transition-colors hover:text-(--color-text-primary) hover:underline">
            Trang chủ
          </Link>
          <ChevronRight size={13} aria-hidden />
          <span className="font-semibold text-(--color-text-primary)">Gợi ý cho thú cưng</span>
        </nav>
      </div>

      {account?.role === 'CUSTOMER' ? (
        <CustomerArea />
      ) : (
        <div className="mx-auto max-w-[1280px] px-5 sm:px-8">
          <EmptyBox title="Gợi ý dành cho khách hàng của PetCare">
            {account ? (
              <p>Tài khoản nhân viên không có thú cưng để gợi ý. Hãy đăng nhập bằng tài khoản khách hàng.</p>
            ) : (
              <>
                <p>Đăng nhập để xem dịch vụ và sản phẩm phù hợp với từng bé nhà bạn.</p>
                <Link to="/auth/login" state={{ from: '/recommend' }} className={BTN}>
                  Đăng nhập
                </Link>
              </>
            )}
          </EmptyBox>
        </div>
      )}
    </div>
  )
}
