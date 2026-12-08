import { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { cn } from '@/lib/utils';
import type { PageResponse } from '../../shared/types';

export interface PagerProps {
  data: Pick<PageResponse<unknown>, 'page' | 'totalPages' | 'totalElements'> & { size?: number };
  unit?: string;
  noun?: string;
  onPage: (page: number) => void;
  size?: number;
  onSizeChange?: (size: number) => void;
  pageSizeOptions?: number[];
  pinned?: boolean;
}

type PageItem = number | { kind: 'ellipsis'; key: string };

const DEFAULT_PAGE_SIZES = [10, 20, 50, 100];

function buildPageItems(current1Based: number, totalPages: number): PageItem[] {
  if (totalPages <= 7) {
    return Array.from({ length: totalPages }, (_, i) => i + 1);
  }
  const anchors = new Set<number>([1, totalPages, current1Based]);
  if (current1Based > 1) anchors.add(current1Based - 1);
  if (current1Based < totalPages) anchors.add(current1Based + 1);
  if (current1Based <= 3) {
    anchors.add(2);
    anchors.add(3);
    anchors.add(4);
  }
  if (current1Based >= totalPages - 2) {
    anchors.add(totalPages - 1);
    anchors.add(totalPages - 2);
    anchors.add(totalPages - 3);
  }
  const sorted = Array.from(anchors)
    .filter((p) => p >= 1 && p <= totalPages)
    .sort((a, b) => a - b);

  const items: PageItem[] = [];
  for (let i = 0; i < sorted.length; i++) {
    const p = sorted[i];
    if (i > 0) {
      const prev = sorted[i - 1];
      if (p - prev === 2) items.push(prev + 1);
      else if (p - prev > 2) items.push({ kind: 'ellipsis', key: `e-${prev}-${p}` });
    }
    items.push(p);
  }
  return items;
}

/**
 * Phân trang phía client cho các bảng danh mục / cấu hình trả về mảng phẳng (không có PageResponse của BE).
 */
export function useClientPagination<T>(items: readonly T[], defaultSize = 20) {
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(defaultSize);
  const totalElements = items.length;
  const totalPages = totalElements === 0 ? 0 : Math.ceil(totalElements / size);
  const safePage = totalPages === 0 ? 0 : Math.min(page, totalPages - 1);
  const rows = items.slice(safePage * size, (safePage + 1) * size);
  return {
    rows,
    pageData: { page: safePage, size, totalElements, totalPages },
    size,
    onPage: setPage,
    onSizeChange: (nextSize: number) => {
      setSize(nextSize);
      setPage(0);
    },
  };
}

/**
 * Chân bảng phân trang dùng chung cho toàn bộ trang quản trị (`page` BE bắt đầu từ 0).
 * Ẩn hoàn toàn khi bảng không có bản ghi (`totalElements === 0`); khi có dữ liệu luôn ghim đáy màn làm việc
 * (nếu có `#ws-pager-slot` và `pinned !== false`), kèm bộ chọn số dòng mỗi trang và danh sách số trang.
 */
export function Pager({ data, unit, noun, onPage, size, onSizeChange, pageSizeOptions, pinned = true }: PagerProps) {
  const [slot, setSlot] = useState<HTMLElement | null>(() =>
    pinned && typeof document !== 'undefined' ? document.getElementById('ws-pager-slot') : null,
  );

  useEffect(() => {
    if (!pinned || typeof document === 'undefined') {
      setSlot(null);
      return;
    }
    setSlot(document.getElementById('ws-pager-slot'));
  }, [pinned]);

  if (data.totalElements === 0) return null;

  const labelUnit = unit ?? noun ?? 'mục';
  const totalPages = Math.max(data.totalPages, 1);
  const current1 = Math.min(Math.max(data.page + 1, 1), totalPages);
  const effectiveSize = size ?? data.size ?? 20;

  const baseSizes = pageSizeOptions ?? DEFAULT_PAGE_SIZES;
  const sizes = baseSizes.includes(effectiveSize) ? baseSizes : [...baseSizes, effectiveSize].sort((a, b) => a - b);

  const items = data.totalPages > 1 ? buildPageItems(current1, data.totalPages) : [];

  const bar = (
    <div
      className={cn(
        'flex flex-wrap items-center justify-between gap-3 border-t border-(--border-color) text-sm text-(--text-secondary)',
        slot
          ? 'bg-(--bg-primary)/95 px-4 py-2.5 backdrop-blur-sm shadow-[0_-4px_12px_-6px_rgba(15,23,42,0.08)] lg:px-6'
          : 'px-4 py-3',
      )}
    >
      <div className="flex flex-wrap items-center gap-3">
        {onSizeChange && (
          <select
            aria-label="Số dòng mỗi trang"
            value={effectiveSize}
            onChange={(e) => onSizeChange(Number(e.target.value))}
            className="h-8 cursor-pointer rounded-lg border border-(--border-color) bg-(--bg-primary) px-2.5 text-xs font-medium text-(--text-primary) outline-none transition-colors hover:border-(--text-tertiary) focus:border-(--color-primary)"
          >
            {sizes.map((n) => (
              <option key={n} value={n}>
                {n} phần tử / trang
              </option>
            ))}
          </select>
        )}
        <span className="text-xs sm:text-sm">
          Trang {current1}/{totalPages} · {data.totalElements} {labelUnit}
        </span>
      </div>

      {data.totalPages > 1 && (
        <nav aria-label="Phân trang" className="flex items-center gap-1">
          <button
            type="button"
            aria-label="Trước"
            disabled={data.page === 0}
            onClick={() => onPage(data.page - 1)}
            className="grid h-8 w-8 place-items-center rounded-lg border border-(--border-color) bg-(--bg-primary) text-(--text-secondary) transition-colors hover:bg-(--bg-secondary) hover:text-(--text-primary) disabled:cursor-not-allowed disabled:opacity-40"
          >
            <ChevronLeft className="h-4 w-4" aria-hidden />
          </button>

          {items.map((item) =>
            typeof item === 'number' ? (
              <button
                key={item}
                type="button"
                aria-label={`Trang ${item}`}
                aria-current={item === current1 ? 'page' : undefined}
                onClick={() => item !== current1 && onPage(item - 1)}
                className={cn(
                  'grid h-8 min-w-8 place-items-center rounded-lg px-2 text-xs font-semibold tabular-nums transition-colors',
                  item === current1
                    ? 'bg-(--color-primary) text-white shadow-xs'
                    : 'text-(--text-secondary) hover:bg-(--bg-secondary) hover:text-(--text-primary)',
                )}
              >
                {item}
              </button>
            ) : (
              <span key={item.key} className="px-1 text-xs text-(--text-tertiary)" aria-hidden>
                …
              </span>
            ),
          )}

          <button
            type="button"
            aria-label="Sau"
            disabled={data.page + 1 >= data.totalPages}
            onClick={() => onPage(data.page + 1)}
            className="grid h-8 w-8 place-items-center rounded-lg border border-(--border-color) bg-(--bg-primary) text-(--text-secondary) transition-colors hover:bg-(--bg-secondary) hover:text-(--text-primary) disabled:cursor-not-allowed disabled:opacity-40"
          >
            <ChevronRight className="h-4 w-4" aria-hidden />
          </button>
        </nav>
      )}
    </div>
  );

  return slot ? createPortal(bar, slot) : bar;
}
