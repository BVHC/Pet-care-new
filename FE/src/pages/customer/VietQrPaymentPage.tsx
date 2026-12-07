// Chuyển khoản VietQR (ADR-0175): hiển thị ảnh QR img.vietqr.io, thông tin ngân hàng có nút copy, đếm ngược và auto-poll 3s đến khi PAID.
import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { Check, Clock, Copy, QrCode, ReceiptText, RotateCw } from 'lucide-react'
import { toast } from 'sonner'
import { EmptyPanel, ErrorPanel, LoadingBlock } from '@/components/customer/shop/panels'
import { BTN_OUTLINE, BTN_PRIMARY, CARD, vnd } from '@/components/customer/shop/styles'
import { toApiError } from '@/shared/api/api-error'
import { CommonPageHero } from '@/shared/components/layout/CommonPageHero'
import { useMyPaymentTransaction } from '@/shared/hooks/usePayment'

function useRemainingText(expiresAt?: string) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    if (!expiresAt) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [expiresAt])
  if (!expiresAt) return '—'
  const diff = Math.max(0, Math.floor((Date.parse(expiresAt) - now) / 1000))
  const mins = String(Math.floor(diff / 60)).padStart(2, '0')
  const secs = String(diff % 60).padStart(2, '0')
  return diff === 0 ? 'Đã hết hạn' : `${mins}:${secs}`
}

function CopyRow({ label, value, highlight }: { label: string; value: string; highlight?: boolean }) {
  const [copied, setCopied] = useState(false)
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(value)
      setCopied(true)
      toast.success(`Đã sao chép ${label.toLowerCase()}`)
      window.setTimeout(() => setCopied(false), 1800)
    } catch {
      toast.error('Trình duyệt không hỗ trợ sao chép tự động')
    }
  }
  return (
    <div className={`flex items-center justify-between gap-3 rounded-xl border px-3.5 py-2.5 ${highlight ? 'border-accent bg-accent-soft' : 'border-(--color-border-default) bg-(--color-surface-page)'}`}>
      <div className="min-w-0">
        <p className="text-[12px] text-(--color-text-secondary)">{label}</p>
        <p className={`truncate font-mono text-[14px] font-bold ${highlight ? 'text-accent' : ''}`}>{value}</p>
      </div>
      <button
        type="button"
        onClick={() => void copy()}
        aria-label={`Sao chép ${label}`}
        className="inline-flex shrink-0 items-center gap-1 rounded-lg border border-(--color-border-default) bg-white px-2.5 py-1.5 text-[12px] font-semibold hover:border-accent hover:text-accent"
      >
        {copied ? <Check size={14} aria-hidden /> : <Copy size={14} aria-hidden />}
        {copied ? 'Đã chép' : 'Sao chép'}
      </button>
    </div>
  )
}

export function VietQrPaymentPage() {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const raw = params.get('transactionId') ?? ''
  const transactionId = /^[1-9]\d{0,9}$/.test(raw) ? Number(raw) : null
  const txn = useMyPaymentTransaction(transactionId, {
    refetchInterval: (q) => (q.state.data?.status === 'PENDING' ? 3000 : false),
  })
  const remaining = useRemainingText(txn.data?.expiresAt)

  useEffect(() => {
    if (!txn.data || txn.data.status === 'PENDING') return
    if (txn.data.status === 'SUCCEEDED') {
      toast.success('Thanh toán chuyển khoản thành công!')
    }
    navigate(`/payment?transactionId=${txn.data.transactionId}`, { replace: true })
  }, [txn.data, navigate])

  const notFound = transactionId === null || (txn.isError && toApiError(txn.error).statusCode === 404)
  const data = txn.data
  const qr = data?.vietQr

  return (
    <div className="bg-(--color-surface-page) pb-24">
      <CommonPageHero
        breadcrumbs={[{ label: 'Đơn hàng', href: '/orders' }, { label: 'Chuyển khoản VietQR' }]}
        title="Thanh toán chuyển khoản VietQR"
        subtitle="Quét mã QR bằng ứng dụng ngân hàng bất kỳ — hệ thống tự động xác nhận khi nhận được tiền."
      />
      <div className="mx-auto max-w-[960px] px-6 pt-8">
        {notFound ? (
          <EmptyPanel icon={<QrCode size={26} aria-hidden />} title="Không tìm thấy giao dịch VietQR" action={{ to: '/orders', label: 'Về đơn hàng của tôi' }}>
            Giao dịch này không tồn tại hoặc không thuộc về bạn.
          </EmptyPanel>
        ) : txn.isError ? (
          <ErrorPanel title="Không tải được mã QR thanh toán" error={txn.error} onRetry={() => void txn.refetch()} retrying={txn.isFetching} />
        ) : !data ? (
          <LoadingBlock label="Đang tải mã QR thanh toán" />
        ) : (
          <section aria-label="Thông tin chuyển khoản VietQR" className={`${CARD} grid gap-8 p-6 md:grid-cols-[320px_minmax(0,1fr)] md:p-8`}>
            <div className="flex flex-col items-center justify-center gap-3 rounded-2xl border border-(--color-border-default) bg-white p-4 text-center">
              {qr?.qrImageUrl ? (
                <img src={qr.qrImageUrl} alt={`Mã VietQR cho giao dịch ${qr.transferContent}`} className="w-full max-w-[280px] rounded-lg object-contain" />
              ) : (
                <div className="grid h-56 w-56 place-items-center rounded-xl bg-(--color-surface-2) p-4 text-[13px] text-(--color-text-secondary)">
                  Chưa có thông tin QR cho giao dịch này.
                </div>
              )}
              <div className="inline-flex items-center gap-1.5 rounded-full bg-amber-50 px-3 py-1 text-[12.5px] font-semibold text-amber-900">
                <Clock size={14} aria-hidden />
                <span>Còn lại: {remaining}</span>
              </div>
            </div>

            <div className="flex flex-col justify-between space-y-5">
              <div className="space-y-3">
                <div className="flex items-baseline justify-between gap-2">
                  <span className="text-[13.5px] text-(--color-text-secondary)">Số tiền cần chuyển</span>
                  <span className="font-friendly text-[24px] font-extrabold text-accent tabular-nums">{vnd(data.amount)}</span>
                </div>
                {qr && (
                  <div className="space-y-2.5">
                    <div className="rounded-xl border border-(--color-border-default) bg-(--color-surface-page) px-3.5 py-2.5">
                      <p className="text-[12px] text-(--color-text-secondary)">Ngân hàng · Chủ tài khoản</p>
                      <p className="text-[14px] font-bold">
                        {qr.bankName}
                        {qr.accountName ? ` · ${qr.accountName}` : ''}
                      </p>
                    </div>
                    <CopyRow label="Số tài khoản" value={qr.accountNo} />
                    <CopyRow label="Số tiền" value={String(data.amount)} />
                    <CopyRow label="Nội dung chuyển khoản" value={qr.transferContent} highlight />
                  </div>
                )}
                <p role="note" className="rounded-xl bg-amber-50 px-3.5 py-2.5 text-[13px] text-amber-950">
                  Vui lòng giữ nguyên số tiền và nội dung chuyển khoản <strong className="font-mono">{qr?.transferContent}</strong> để hệ thống tự động đối soát. Trang sẽ tự chuyển khi nhận được tiền.
                </p>
              </div>

              <div className="flex flex-wrap items-center justify-between gap-3 border-t border-(--color-border-default) pt-4">
                <span className="inline-flex items-center gap-2 text-[12.5px] text-(--color-text-secondary)">
                  <span className="h-2 w-2 animate-pulse rounded-full bg-emerald-600" aria-hidden />
                  Đang chờ biến động số dư (tự kiểm tra mỗi 3 giây)
                </span>
                <div className="flex flex-wrap gap-2">
                  <button type="button" onClick={() => void txn.refetch()} disabled={txn.isFetching} className={BTN_OUTLINE}>
                    <RotateCw size={15} aria-hidden className={txn.isFetching ? 'animate-spin motion-reduce:animate-none' : ''} />
                    Kiểm tra ngay
                  </button>
                  <Link to={`/order/${data.onlineOrderId}`} className={BTN_PRIMARY}>
                    <ReceiptText size={16} aria-hidden />
                    Về đơn hàng
                  </Link>
                </div>
              </div>
            </div>
          </section>
        )}
      </div>
    </div>
  )
}

