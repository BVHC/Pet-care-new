// Đặt hàng online (UC62, shop-v1 #5–7, BR-BH-08): trái là hàng trong giỏ + báo giá (ST09); phải chọn địa chỉ trong sổ, một chi nhánh xử lý đủ hàng, phương thức thanh toán, đặt đơn rồi sang cổng (UC63).
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Banknote, CreditCard, Landmark, MapPin, Minus, Plus, QrCode, ShoppingCart,  Store, Trash2, Wallet, type LucideIcon } from 'lucide-react'
import { toast } from 'sonner'
import { EmptyPanel, ErrorPanel, InlineError, LoadingBlock } from '@/components/customer/shop/panels'
import { ProductThumb } from '@/components/customer/shop/ProductThumb'
import { BTN_PRIMARY, CARD, H2, vnd } from '@/components/customer/shop/styles'
import { useCartEditor } from '@/components/customer/shop/useCartEditor'
import { GATEWAY_CLOSED, usePayOrder } from '@/components/customer/shop/usePayOrder'
import { plainMessage, toApiError } from '@/shared/api/api-error'
import { shopApi } from '@/shared/api/shop.api'
import { useAddresses } from '@/shared/hooks/useProfile'
import { useCart, useFulfillmentBranches, useOnlineOrderQuote, useShopMutation } from '@/shared/hooks/useShop'
import { CommonPageHero } from '@/shared/components/layout/CommonPageHero'
import type { Address } from '@/shared/types/profile'
import { SHOP_LIMITS, type Cart, type FulfillmentBranch, type OnlineOrderQuote } from '@/shared/types/shop'

function Choice({ name, checked, onChange, disabled, children }: { name: string; checked: boolean; onChange: () => void; disabled?: boolean; children: React.ReactNode }) {
  return (
    <label className={`flex items-start gap-3 rounded-xl border p-3 text-[14px] ${disabled ? 'cursor-not-allowed opacity-60' : 'cursor-pointer'} ${checked ? 'border-accent bg-accent-soft' : 'border-(--color-border-default) bg-white'}`}>
      <input type="radio" name={name} checked={checked} onChange={onChange} disabled={disabled} className="mt-1 accent-[#a43324]" />
      <span className="min-w-0">{children}</span>
    </label>
  )
}

const addressText = (a: Address) => [a.addressLine, a.ward, a.province].filter(Boolean).join(', ')

/** BE trả 404 cho địa chỉ không có HOẶC của khách khác (ADR-0144): nói rõ để khách chọn lại; lỗi khác giữ nguyên thông báo của BE. */
function checkoutError(e: unknown): string {
  const err = toApiError(e)
  return err.statusCode === 404 && /địa chỉ/i.test(err.message) ? 'Địa chỉ giao hàng không hợp lệ hoặc không còn trong sổ địa chỉ của bạn. Hãy chọn lại địa chỉ.' : plainMessage(err)
}

function AddressStep({ addresses, value, onChange }: { addresses: Address[]; value: number | null; onChange: (id: number) => void }) {
  return (
    <section aria-labelledby="co-address" className={`${CARD} space-y-3 p-5`}>
      <h2 id="co-address" className={`${H2} flex items-center gap-2`}>
        <MapPin size={18} aria-hidden className="text-accent" /> Địa chỉ giao hàng
      </h2>
      {addresses.length === 0 ? (
        <p className="text-[14px] text-(--color-text-secondary)">Bạn chưa có địa chỉ nào trong sổ địa chỉ.</p>
      ) : (
        <div role="radiogroup" aria-labelledby="co-address" className="space-y-2">
          {addresses.map((a) => (
            <Choice key={a.addressId} name="address" checked={value === a.addressId} onChange={() => onChange(a.addressId)}>
              <span className="font-bold">
                {a.receiverName} · {a.receiverPhone}
                {a.isDefault && <span className="ml-2 rounded-full bg-white px-2 py-0.5 text-[11px] text-accent">Mặc định</span>}
              </span>
              <span className="block text-(--color-text-secondary)">{addressText(a)}</span>
            </Choice>
          ))}
        </div>
      )}
      <Link to="/account/addresses" className="inline-block text-[13px] font-semibold text-accent hover:underline">
        {addresses.length === 0 ? 'Thêm địa chỉ trong sổ địa chỉ' : 'Quản lý sổ địa chỉ'}
      </Link>
    </section>
  )
}

function BranchStep({ branches, value, onChange }: { branches: FulfillmentBranch[]; value: number | null; onChange: (id: number) => void }) {
  return (
    <section aria-labelledby="co-branch" className={`${CARD} space-y-3 p-5`}>
      <h2 id="co-branch" className={`${H2} flex items-center gap-2`}>
        <Store size={18} aria-hidden className="text-accent" /> Chi nhánh xử lý đơn
      </h2>
      {branches.length === 0 ? (
        <p role="note" className="rounded-xl bg-amber-50 px-3 py-2 text-[13.5px] text-amber-950">
          Hiện chưa có chi nhánh nào còn đủ hàng cho cả giỏ. Hãy giảm số lượng hoặc bỏ bớt sản phẩm trong giỏ hàng.
        </p>
      ) : (
        <div role="radiogroup" aria-labelledby="co-branch" className="space-y-2">
          {branches.map((b) => (
            <Choice key={b.branchId} name="branch" checked={value === b.branchId} onChange={() => onChange(b.branchId)}>
              <span className="font-bold">{b.name}</span>
              <span className="block text-(--color-text-secondary)">{b.address}</span>
            </Choice>
          ))}
        </div>
      )}
    </section>
  )
}

// `logo` là ảnh thương hiệu trong public/imgs/payment; không có thì hiện biểu tượng thay thế (COD, VietQR).
type PaymentMethod = { id: 'VNPAY' | 'STRIPE' | 'VIETQR' | 'COD' | 'MOMO' | 'ZALOPAY'; Icon: LucideIcon; logo?: string; title: string; note: string; soon: boolean }
const PAYMENT_METHODS: PaymentMethod[] = [
  { id: 'VNPAY', Icon: CreditCard, logo: '/imgs/payment/vnpay.svg', title: 'Thanh toán online qua VNPay', note: 'Chọn hình thức ngay tại cổng thanh toán.', soon: false },
  // { id: 'STRIPE', Icon: CreditCard, title: 'Thanh toán thẻ quốc tế (Stripe)', note: 'Visa, Mastercard qua cổng Stripe Checkout.', soon: false },
  { id: 'VIETQR', Icon: QrCode, title: 'Chuyển khoản ngân hàng (VietQR)', note: 'Quét mã QR bằng app ngân hàng, tự động xác nhận.', soon: false },
  { id: 'COD', Icon: Banknote, title: 'Thanh toán khi nhận hàng (COD)', note: 'Trả tiền mặt cho người giao hàng.', soon: false },
  // { id: 'MOMO', Icon: Smartphone, logo: '/imgs/payment/momo.png', title: 'Ví MoMo', note: 'Thanh toán bằng ví điện tử MoMo.', soon: true },
  // { id: 'ZALOPAY', Icon: Wallet, logo: '/imgs/payment/zalopay.svg', title: 'Ví ZaloPay', note: 'Thanh toán bằng ví điện tử ZaloPay.', soon: true },
]
type PaymentId = PaymentMethod['id']

const GATEWAY_METHODS = [
  { Icon: Landmark, label: 'Thẻ ATM nội địa' },
  { Icon: CreditCard, label: 'Thẻ quốc tế' },
  { Icon: QrCode, label: 'QR ngân hàng' },
]

/** Đặt hàng hỗ trợ VNPay (`ONLINE`), VietQR (`VIETQR`) và `COD`; ví điện tử mờ "Sắp có". */
function PaymentStep({ value, onChange }: { value: PaymentId; onChange: (id: PaymentId) => void }) {
  return (
    <section aria-labelledby="co-payment" className={`${CARD} space-y-3 p-5`}>
      <h2 id="co-payment" className={`${H2} flex items-center gap-2`}>
        <Wallet size={18} aria-hidden className="text-accent" /> Phương thức thanh toán
      </h2>
      <div role="radiogroup" aria-labelledby="co-payment" className="space-y-2">
        {PAYMENT_METHODS.map(({ id, Icon, logo, title, note, soon }) => (
          <Choice key={id} name="payment" checked={value === id} onChange={() => onChange(id)} disabled={soon}>
            <span className="flex items-center gap-3">
              <span aria-hidden className="grid h-10 w-[88px] shrink-0 place-items-center rounded-lg border border-(--color-border-default) bg-white">
                {logo ? <img src={logo} alt="" className="max-h-8 max-w-[72px] object-contain" /> : <Icon size={32} strokeWidth={1.75} className="text-accent" />}
              </span>
              <span className="min-w-0">
                <span className="flex items-center gap-2 font-bold">
                  {title}
                  {soon && <span className="rounded-full bg-(--color-surface-2) px-2 py-0.5 text-[11px] font-semibold text-(--color-text-secondary)">Sắp có</span>}
                </span>
                <span className="block text-(--color-text-secondary)">{note}</span>
                {id === 'VNPAY' && (
                  <span className="mt-1.5 flex flex-wrap gap-1.5">
                    {GATEWAY_METHODS.map(({ Icon: G, label }) => (
                      <span key={label} className="inline-flex items-center gap-1 rounded-full border border-(--color-border-default) bg-white px-2 py-0.5 text-[11.5px] text-(--color-text-secondary)">
                        <G size={12} aria-hidden /> {label}
                      </span>
                    ))}
                  </span>
                )}
              </span>
            </span>
          </Choice>
        ))}
      </div>
      {value === 'COD' && (
        <p role="note" className="rounded-xl bg-(--color-surface-2) px-3 py-2 text-[13px] text-(--color-text-secondary)">
          Bạn sẽ thanh toán tiền mặt cho người giao hàng khi nhận đơn.
        </p>
      )}
      {value === 'VIETQR' && (
        <p role="note" className="rounded-xl bg-(--color-surface-2) px-3 py-2 text-[13px] text-(--color-text-secondary)">
          Mã QR chuyển khoản sẽ hiển thị ngay sau khi đặt đơn và tự động xác nhận ngay khi tiền về tài khoản.
        </p>
      )}
    </section>
  )
}

function OrderSummary({
  cart,
  quote,
  quoting,
  cartBusy,
  cartError,
  onQuantity,
  onRemove,
  error,
  quoteError,
  canOrder,
  submitting,
  payment,
  onOrder,
}: {
  cart: Cart
  quote?: OnlineOrderQuote
  quoting: boolean
  cartBusy: boolean
  cartError: string
  onQuantity: (productId: number, qty: number) => void
  onRemove: (productId: number, name: string) => void
  error: string
  quoteError: string
  canOrder: boolean
  submitting: boolean
  payment: PaymentId
  onOrder: () => void
}) {
  const count = cart.items.reduce((sum, i) => sum + i.quantity, 0)
  const editDisabled = submitting || cartBusy
  return (
    <aside aria-label="Tóm tắt đơn hàng" className={`${CARD} space-y-4 p-6 lg:sticky lg:top-[72px]`}>
      <div className="flex items-baseline justify-between gap-3">
        <h2 className={H2}>Đơn hàng của bạn</h2>
        <span className="text-[13px] text-(--color-text-secondary)">{count} sản phẩm</span>
      </div>
      <InlineError message={cartError} />
      <ul className="divide-y divide-(--color-border-default)">
        {cart.items.map((i) => (
          <li key={i.productId} className="flex items-center gap-3.5 py-3.5 first:pt-0">
            <ProductThumb url={i.imageUrl} />
            <div className="min-w-0 flex-1">
              <Link to={`/shop/${i.productId}`} className="line-clamp-2 text-[14px] font-bold hover:text-accent">
                {i.name}
              </Link>
              <p className="text-[12.5px] text-(--color-text-secondary)">
                {vnd(i.unitPrice)} / {i.unit}
              </p>
              {!i.available && <span className="mt-0.5 block text-[12px] font-bold text-red-700">Hết hàng</span>}
            </div>
            <div className="inline-flex items-center rounded-lg border border-(--color-border-default) bg-(--color-surface-page)">
              <button
                type="button"
                onClick={() => onQuantity(i.productId, i.quantity - 1)}
                disabled={editDisabled || i.quantity <= SHOP_LIMITS.minQuantity}
                aria-label={`Giảm số lượng ${i.name}`}
                className="grid h-8 w-8 place-items-center text-(--color-text-secondary) transition-colors hover:text-accent disabled:pointer-events-none disabled:opacity-40"
              >
                <Minus size={14} />
              </button>
              <span className="min-w-7 text-center text-[13px] font-bold tabular-nums" aria-label={`Số lượng ${i.name}`}>
                {i.quantity}
              </span>
              <button
                type="button"
                onClick={() => onQuantity(i.productId, i.quantity + 1)}
                disabled={editDisabled || i.quantity >= SHOP_LIMITS.maxQuantity}
                aria-label={`Tăng số lượng ${i.name}`}
                className="grid h-8 w-8 place-items-center text-(--color-text-secondary) transition-colors hover:text-accent disabled:pointer-events-none disabled:opacity-40"
              >
                <Plus size={14} />
              </button>
            </div>
            <span className="min-w-[84px] text-right text-[14px] font-bold tabular-nums">{vnd(i.unitPrice * i.quantity)}</span>
            <button
              type="button"
              onClick={() => onRemove(i.productId, i.name)}
              disabled={editDisabled}
              aria-label={`Xóa ${i.name}`}
              className="grid h-8 w-8 shrink-0 place-items-center rounded-lg text-(--color-text-secondary) transition-colors hover:bg-red-50 hover:text-red-700 disabled:pointer-events-none disabled:opacity-40"
            >
              <Trash2 size={15} />
            </button>
          </li>
        ))}
      </ul>
      <dl className="space-y-2 border-t border-(--color-border-default) pt-3.5 text-[14px]">
        <div className="flex justify-between">
          <dt className="text-(--color-text-secondary)">Tạm tính</dt>
          <dd className="tabular-nums">{vnd(quote?.subtotal ?? cart.subtotal)}</dd>
        </div>
        <div className="flex justify-between">
          <dt className="text-(--color-text-secondary)">Phí vận chuyển</dt>
          <dd className="tabular-nums">{quote ? (quote.freeShippingApplied || quote.shippingFee === 0 ? 'Miễn phí' : vnd(quote.shippingFee)) : quoting ? 'Đang tính…' : '—'}</dd>
        </div>
        <div className="flex justify-between pt-1 font-friendly text-[20px] font-extrabold">
          <dt>Tổng cộng</dt>
          <dd className="text-accent tabular-nums">{quote ? vnd(quote.total) : '—'}</dd>
        </div>
      </dl>
      <div className="space-y-2.5 border-t border-(--color-border-default) pt-3.5">
        <InlineError message={error} />
        <InlineError message={quoteError} />
        <p className="text-[12.5px] text-(--color-text-secondary)">Giá và phí được chốt khi đặt đơn.</p>
        <button type="button" onClick={onOrder} disabled={!canOrder} className={`${BTN_PRIMARY} w-full`}>
          {submitting ? 'Đang đặt hàng…' : payment === 'COD' ? 'Đặt hàng (COD)' : payment === 'VIETQR' ? 'Đặt hàng & lấy mã QR' : 'Đặt hàng và thanh toán'}
        </button>
      </div>
    </aside>
  )
}

export function CheckoutPage() {
  const navigate = useNavigate()
  const cart = useCart()
  const hasItems = (cart.data?.items.length ?? 0) > 0
  const addresses = useAddresses()
  const branches = useFulfillmentBranches(hasItems)
  const [addressPick, setAddressPick] = useState<number | null>(null)
  const [branchPick, setBranchPick] = useState<number | null>(null)
  const [payment, setPayment] = useState<PaymentId>('VNPAY')
  const [error, setError] = useState('')
  // Đặt đơn dọn giỏ và làm mới giỏ / báo giá ngay trước khi sang cổng: giữ nguyên màn đang xem cho đến khi chuyển trang.
  const [frozen, setFrozen] = useState<{ cart: Cart; quote?: OnlineOrderQuote } | null>(null)
  const place = useShopMutation(shopApi.placeOrder)
  const { pay, gatewayClosed } = usePayOrder()
  const cartEditor = useCartEditor()

  const addressList = addresses.data ?? []
  const addressId = addressList.some((a) => a.addressId === addressPick) ? addressPick : (addressList.find((a) => a.isDefault) ?? addressList[0])?.addressId ?? null
  const branchList = branches.data ?? []
  const branchId = branchList.some((b) => b.branchId === branchPick) ? branchPick : (branchList[0]?.branchId ?? null)
  const quote = useOnlineOrderQuote(addressId != null && branchId != null && !frozen ? { branchId, addressId } : null)
  const submitting = frozen !== null

  const submit = async () => {
    if (addressId == null || branchId == null || !cart.data || (payment !== 'VNPAY' && payment !== 'STRIPE' && payment !== 'VIETQR' && payment !== 'COD')) return
    const paymentMethod = payment === 'COD' ? 'COD' : payment === 'VIETQR' ? 'VIETQR' : payment === 'STRIPE' ? 'STRIPE' : 'ONLINE'
    setError('')
    setFrozen({ cart: cart.data, quote: quote.data })
    try {
      const order = await place.mutateAsync({ branchId, addressId, paymentMethod })
      if (paymentMethod === 'COD') {
        toast.success(`Đã đặt đơn ${order.code} (COD)`)
        navigate(`/order/${order.onlineOrderId}`)
        return
      }
      if (gatewayClosed) {
        // Đơn thật đã đặt và đang giữ hàng; payment chưa có BE nên không mở cổng, hạn thanh toán xem ở chi tiết đơn.
        toast.info(`Đã đặt đơn ${order.code} và đang giữ hàng cho bạn. ${GATEWAY_CLOSED}, bạn quay lại thanh toán sau.`)
        navigate(`/order/${order.onlineOrderId}`)
        return
      }
      try {
        await pay(order.onlineOrderId)
      } catch (e) {
        // Đơn đã đặt và đang giữ hàng; thanh toán lại được từ chi tiết đơn.
        toast.error(`Đã đặt đơn ${order.code} nhưng chưa mở được cổng thanh toán: ${plainMessage(toApiError(e))}`)
        navigate(`/order/${order.onlineOrderId}`)
      }
    } catch (e) {
      setError(checkoutError(e))
      setFrozen(null)
    }
  }

  const shown = frozen?.cart ?? cart.data
  return (
    <div className="bg-(--color-surface-page) pb-24">
      <CommonPageHero breadcrumbs={[{ label: 'Giỏ hàng', href: '/cart' }, { label: 'Đặt hàng' }]} title="Đặt hàng" subtitle="Kiểm tra sản phẩm, chọn địa chỉ, chi nhánh và phương thức thanh toán." />
      <div className="mx-auto max-w-[1280px] space-y-4 px-8 pt-8">
        {cart.isError ? (
          <ErrorPanel title="Không tải được giỏ hàng" error={cart.error} onRetry={() => void cart.refetch()} retrying={cart.isFetching} />
        ) : !shown || addresses.isPending ? (
          <LoadingBlock label="Đang tải thông tin đặt hàng" />
        ) : shown.items.length === 0 ? (
          <>
            {/* Giỏ bị dọn ở nơi khác giữa lúc đặt: form biến mất nên lỗi đặt đơn phải hiện ở đây. */}
            <InlineError message={error} />
            <EmptyPanel icon={<ShoppingCart size={26} aria-hidden />} title="Giỏ hàng trống" action={{ to: '/shop', label: 'Khám phá cửa hàng' }}>
              Hãy thêm sản phẩm vào giỏ trước khi đặt hàng.
            </EmptyPanel>
          </>
        ) : (
          <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_460px]">
            <OrderSummary
              cart={shown}
              quote={frozen ? frozen.quote : quote.data}
              quoting={quote.isFetching}
              cartBusy={cartEditor.busy}
              cartError={cartEditor.error}
              onQuantity={(productId, qty) => cartEditor.run(() => shopApi.setCartItem(productId, { quantity: qty }))}
              onRemove={(productId, name) => cartEditor.run(() => shopApi.removeCartItem(productId), `Đã xóa "${name}" khỏi giỏ`)}
              error={error}
              quoteError={quote.isError && !submitting ? checkoutError(quote.error) : ''}
              canOrder={!submitting && !cartEditor.busy && quote.isSuccess && !quote.isFetching && (payment === 'VNPAY' || payment === 'STRIPE' || payment === 'VIETQR' || payment === 'COD')}
              submitting={submitting}
              payment={payment}
              onOrder={() => void submit()}
            />
            <div className="space-y-5">
              <AddressStep addresses={addressList} value={addressId} onChange={setAddressPick} />
              <BranchStep branches={branchList} value={branchId} onChange={setBranchPick} />
              <PaymentStep value={payment} onChange={setPayment} />
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
