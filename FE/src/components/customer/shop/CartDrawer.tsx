// Ngăn giỏ hàng trượt từ bên phải (UC61): xem nhanh, đổi số lượng, xóa dòng rồi sang đặt hàng; trang /cart vẫn giữ để xem đầy đủ. Chỉ khách hàng mở được
// (nút giỏ ở header và "Thêm vào giỏ"), nên truy vấn giỏ chạy khi ngăn mở và không bao giờ gặp 401/403.
import { useEffect, useRef } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Minus, Plus, ShoppingBag, ShoppingCart, Trash2 } from 'lucide-react';
import { Sheet, SheetContent, SheetHeader, SheetTitle } from '@/components/ui/sheet';
import { useCart } from '@/shared/hooks/useShop';
import { useCartDrawer } from '@/shared/stores/cart-drawer.store';
import { shopApi } from '@/shared/api/shop.api';
import { ROUTES } from '@/shared/constants/routes';
import { SHOP_LIMITS, type CartItem } from '@/shared/types/shop';
import { InlineError } from './panels';
import { ProductThumb } from './ProductThumb';
import { BTN_OUTLINE, BTN_PRIMARY, H2, vnd } from './styles';
import { useCartEditor } from './useCartEditor';

const STEP_BTN = 'grid h-7 w-7 place-items-center rounded-lg border border-(--color-border-default) bg-white hover:border-accent hover:text-accent disabled:pointer-events-none disabled:opacity-50';

function DrawerRow({ item, busy, onQuantity, onRemove }: { item: CartItem; busy: boolean; onQuantity: (qty: number) => void; onRemove: () => void }) {
  return (
    <li className="flex gap-3 py-3">
      <ProductThumb url={item.imageUrl} className="h-16 w-16" />
      <div className="min-w-0 flex-1">
        <Link to={`/shop/${item.productId}`} className="line-clamp-2 text-[13.5px] font-bold hover:text-accent">
          {item.name}
        </Link>
        <p className="text-[12.5px] text-(--color-text-secondary)">
          {vnd(item.unitPrice)} / {item.unit}
        </p>
        {!item.available && <p className="text-[12px] font-bold text-red-700">Hết hàng</p>}
        <div className="mt-1.5 flex items-center justify-between gap-2">
          <div className="flex items-center gap-1.5">
            <button type="button" className={STEP_BTN} onClick={() => onQuantity(item.quantity - 1)} disabled={busy || item.quantity <= SHOP_LIMITS.minQuantity} aria-label={`Giảm số lượng ${item.name}`}>
              <Minus size={13} aria-hidden />
            </button>
            <span className="min-w-6 text-center text-[13px] font-bold tabular-nums" aria-label={`Số lượng ${item.name}`}>
              {item.quantity}
            </span>
            <button type="button" className={STEP_BTN} onClick={() => onQuantity(item.quantity + 1)} disabled={busy || item.quantity >= SHOP_LIMITS.maxQuantity} aria-label={`Tăng số lượng ${item.name}`}>
              <Plus size={13} aria-hidden />
            </button>
          </div>
          <span className="text-[13.5px] font-bold text-accent tabular-nums">{vnd(item.unitPrice * item.quantity)}</span>
        </div>
      </div>
      <button type="button" onClick={onRemove} disabled={busy} className="self-start p-1 text-(--color-text-secondary) hover:text-red-700 disabled:opacity-50" aria-label={`Xóa ${item.name}`}>
        <Trash2 size={15} aria-hidden />
      </button>
    </li>
  );
}

function DrawerBody() {
  const cart = useCart();
  const { error, busy, run } = useCartEditor();
  const items = cart.data?.items ?? [];
  const count = items.reduce((sum, i) => sum + i.quantity, 0);
  const soldOut = items.some((i) => !i.available);

  return (
    <>
      <SheetHeader className="border-b border-(--color-border-default) pr-12">
        <SheetTitle className={`${H2} flex items-center gap-2`}>
          <ShoppingCart size={18} aria-hidden className="text-accent" />
          Giỏ hàng{count > 0 && ` (${count})`}
        </SheetTitle>
      </SheetHeader>

      <div className="min-h-0 flex-1 overflow-y-auto px-4">
        {cart.isError ? (
          <div role="alert" className="py-10 text-center text-[13.5px] text-(--color-text-secondary)">
            <p>Không tải được giỏ hàng.</p>
            <button type="button" onClick={() => void cart.refetch()} className="mt-2 font-semibold text-accent hover:underline">
              Thử lại
            </button>
          </div>
        ) : !cart.data ? (
          <p role="status" className="py-10 text-center text-[13.5px] text-(--color-text-secondary)">
            Đang tải giỏ hàng…
          </p>
        ) : items.length === 0 ? (
          <div className="py-14 text-center">
            <span className="mx-auto grid h-14 w-14 place-items-center rounded-full bg-(--color-accent-soft) text-accent">
              <ShoppingBag size={24} aria-hidden />
            </span>
            <p className="mt-3 font-friendly text-[18px] font-extrabold">Giỏ hàng trống</p>
            <p className="mt-1 text-[13.5px] text-(--color-text-secondary)">Thêm sản phẩm vào giỏ để bắt đầu mua sắm cho boss yêu nhé.</p>
            <Link to={ROUTES.shop} className={`${BTN_PRIMARY} mt-5`}>
              Khám phá cửa hàng
            </Link>
          </div>
        ) : (
          <ul className="divide-y divide-(--color-border-default)">
            {items.map((item) => (
              <DrawerRow
                key={item.productId}
                item={item}
                busy={busy}
                onQuantity={(qty) => run(() => shopApi.setCartItem(item.productId, { quantity: qty }))}
                onRemove={() => run(() => shopApi.removeCartItem(item.productId), `Đã xóa "${item.name}" khỏi giỏ`)}
              />
            ))}
          </ul>
        )}
      </div>

      {cart.data && items.length > 0 && (
        <div className="space-y-3 border-t border-(--color-border-default) p-4">
          <InlineError message={error} />
          {soldOut && (
            <p role="note" className="rounded-xl bg-amber-50 px-3 py-2 text-[12.5px] font-medium text-amber-900">
              Có sản phẩm đã hết hàng, hãy xóa khỏi giỏ để đặt hàng.
            </p>
          )}
          <div className="flex items-baseline justify-between">
            <span className="text-[14px] text-(--color-text-secondary)">Tạm tính</span>
            <span className="font-friendly text-[20px] font-extrabold text-accent tabular-nums">{vnd(cart.data.subtotal)}</span>
          </div>
          <p className="text-[12.5px] text-(--color-text-secondary)">Phí vận chuyển được tính ở bước đặt hàng.</p>
          {soldOut ? (
            <button type="button" disabled className={`${BTN_PRIMARY} w-full`}>
              Thanh toán
            </button>
          ) : (
            <Link to={ROUTES.checkout} className={`${BTN_PRIMARY} w-full`}>
              Thanh toán
            </Link>
          )}
          <Link to={ROUTES.cart} className={`${BTN_OUTLINE} w-full`}>
            Xem giỏ hàng
          </Link>
        </div>
      )}
    </>
  );
}

export function CartDrawer() {
  const open = useCartDrawer((s) => s.open);
  const setOpen = useCartDrawer((s) => s.setOpen);
  const { pathname } = useLocation();

  // Radix không tự đóng khi đổi route (bấm Thanh toán, Xem giỏ hàng, tên sản phẩm...). Chỉ đóng khi đường dẫn thật sự đổi, không đóng lúc mới gắn.
  const lastPath = useRef(pathname);
  useEffect(() => {
    if (lastPath.current === pathname) return;
    lastPath.current = pathname;
    setOpen(false);
  }, [pathname, setOpen]);
  // Gỡ ngăn (đăng xuất, Back sang route ngoài PublicLayout) khi cờ còn mở thì lần gắn sau sẽ tự bật lên.
  useEffect(() => () => setOpen(false), [setOpen]);

  return (
    <Sheet open={open} onOpenChange={setOpen}>
      <SheetContent side="right" className="w-full gap-0 bg-white p-0 sm:max-w-[420px]">
        <DrawerBody />
      </SheetContent>
    </Sheet>
  );
}
