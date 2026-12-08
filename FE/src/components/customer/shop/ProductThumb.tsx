import { ShoppingBag } from 'lucide-react';

/** Ảnh nhỏ của dòng hàng (ngăn giỏ, đặt hàng); không có ảnh thì hiện biểu tượng túi. */
export function ProductThumb({ url, className = 'h-16 w-16' }: { url?: string | null; className?: string }) {
  return url ? (
    <img src={url} alt="" loading="lazy" className={`${className} shrink-0 rounded-xl border border-(--color-border-default) object-cover`} />
  ) : (
    <span aria-hidden className={`${className} grid shrink-0 place-items-center rounded-xl bg-(--color-accent-soft) text-accent`}>
      <ShoppingBag size={20} />
    </span>
  );
}
