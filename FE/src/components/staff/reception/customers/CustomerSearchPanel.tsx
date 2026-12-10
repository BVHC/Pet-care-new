/**
 * Tra cứu khách & thú cưng (UC23) ở quầy lễ tân: theo SĐT, họ tên, email hoặc tên thú.
 * Một SĐT có thể ra nhiều hồ sơ: mỗi hồ sơ hiện họ tên, email đã che và thú cưng để chọn đúng người (BR-KH-10).
 */
import { useState } from 'react';
import { Search, UserPlus, X } from 'lucide-react';
import { Pager } from '@/components/admin/Pager';
import { Button } from '@/components/ui/button';
import { cn } from '@/lib/utils';
import { plainMessage, toApiError } from '@/shared/api/api-error';
import { useDebounce } from '@/shared/hooks/useDebounce';
import { useCustomerLookup } from '@/domains/pets/hooks/useCustomerPet';
import { SpeciesIcon } from '@/components/customer/pets/pet-presentation';
import { CHANNEL_LABEL } from '@/domains/pets/labels';
import type { CustomerSearchItem, CustomerSearchQuery } from '@/domains/pets/types';

type Mode = 'phone' | 'name' | 'email' | 'petName';

const MODES: { mode: Mode; label: string; placeholder: string }[] = [
  { mode: 'phone', label: 'SĐT', placeholder: '0905111222' },
  { mode: 'name', label: 'Họ tên', placeholder: 'Lê Hoàng Long' },
  { mode: 'email', label: 'Email', placeholder: 'khach@petcare.vn' },
  { mode: 'petName', label: 'Tên thú', placeholder: 'Mochi' },
];

/** SĐT tra chính xác nên chỉ gửi khi đủ 10 số. */
function queryOf(mode: Mode, term: string): CustomerSearchQuery {
  if (mode === 'phone') return { phone: /^0\d{9}$/.test(term) ? term : '' };
  return { [mode]: term };
}

export function CustomerSearchPanel({
  onOpenCustomer,
  onCreateCustomer,
  showTitle = true,
}: {
  onOpenCustomer: (customerId: number) => void;
  /** Chỉ lễ tân tạo hồ sơ (UC22); bỏ trống thì ẩn nút tạo (bác sĩ, nhân viên chăm sóc chỉ tra cứu). */
  onCreateCustomer?: () => void;
  /** Trang đã có h1 cùng tên thì bỏ tiêu đề của panel. */
  showTitle?: boolean;
}) {
  const [mode, setMode] = useState<Mode>('phone');
  const [term, setTerm] = useState('');
  const [page, setPage] = useState(0);
  const trimmed = term.trim();
  const debounced = useDebounce(trimmed, 250);
  const waitingForPhone = mode === 'phone' && trimmed !== '' && !/^0\d{9}$/.test(trimmed);
  const lookup = useCustomerLookup(
    { ...queryOf(mode, debounced), ...(page > 0 ? { page } : {}) },
    { allowEmpty: !waitingForPhone },
  );
  const active = MODES.find((m) => m.mode === mode)!;
  // Trong 250 ms debounce (hoặc khi placeholder còn là kết quả của truy vấn trước), ẩn kết quả cũ để tránh nháy sai.
  const synced = trimmed === debounced;
  const items = !waitingForPhone && synced && !lookup.isPlaceholderData ? (lookup.data?.content ?? []) : [];
  const total = lookup.data?.totalElements ?? items.length;
  const loading = !waitingForPhone && (lookup.isLoading || !synced || lookup.isPlaceholderData) && items.length === 0;

  return (
    <section aria-label="Tra cứu khách hàng" className="flex h-full flex-col">
      <div className="space-y-3 border-b border-(--ws-line) p-4">
        {(showTitle || onCreateCustomer) && (
          <div className="flex items-center justify-between gap-2">
            {showTitle && <h2 className="font-semibold">Tra cứu khách & thú cưng</h2>}
            {onCreateCustomer && (
              <Button size="sm" onClick={onCreateCustomer}>
                <UserPlus className="h-4 w-4" aria-hidden /> Tạo hồ sơ mới
              </Button>
            )}
          </div>
        )}
        <form role="search" onSubmit={(e) => e.preventDefault()} className="space-y-3">
          <div role="group" aria-label="Tra cứu theo" className="flex flex-wrap gap-1">
            {MODES.map((m) => (
              <button
                key={m.mode}
                type="button"
                aria-pressed={mode === m.mode}
                onClick={() => {
                  setMode(m.mode);
                  setPage(0);
                }}
                className={cn(
                  'rounded-full px-3 py-1 text-xs font-medium',
                  mode === m.mode ? 'bg-(--ws-accent) text-white' : 'bg-(--ws-raised) text-(--ws-ink-2) hover:text-(--ws-ink)',
                )}
              >
                {m.label}
              </button>
            ))}
          </div>
          <div className="flex gap-2">
            <div className="relative flex-1">
              <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-(--ws-ink-3)" aria-hidden />
              <input
                aria-label={`Tra cứu theo ${active.label}`}
                value={term}
                onChange={(e) => {
                  setTerm(e.target.value);
                  setPage(0);
                }}
                placeholder={active.placeholder}
                inputMode={mode === 'phone' ? 'tel' : undefined}
                autoComplete="off"
                className="h-10 w-full rounded-lg border border-(--ws-line-strong) bg-(--ws-surface) pl-9 pr-3 text-sm text-(--ws-ink) placeholder:text-(--ws-ink-3)"
              />
            </div>
            {term !== '' && (
              <Button
                type="button"
                variant="outline"
                onClick={() => {
                  setTerm('');
                  setPage(0);
                }}
              >
                <X className="h-4 w-4" aria-hidden /> Xóa lọc
              </Button>
            )}
          </div>
        </form>
        {waitingForPhone && <p className="text-xs text-(--ws-ink-3)">Nhập đủ 10 số điện thoại để tra cứu.</p>}
      </div>

      <div className="flex-1 overflow-y-auto p-4">
        {lookup.isError && <p role="alert" className="text-sm text-red-600">{plainMessage(toApiError(lookup.error))}</p>}
        {loading && <p className="py-10 text-center text-sm text-(--ws-ink-2)">Đang tải danh sách khách hàng...</p>}
        {!waitingForPhone && synced && lookup.isSuccess && !lookup.isFetching && items.length === 0 && (
          <div className="py-10 text-center text-sm text-(--ws-ink-2)">
            <p>{trimmed ? 'Không tìm thấy hồ sơ phù hợp.' : 'Chưa có hồ sơ khách hàng nào.'}</p>
            {onCreateCustomer && (
              <Button className="mt-3" size="sm" variant="outline" onClick={onCreateCustomer}>
                <UserPlus className="h-4 w-4" aria-hidden /> Tạo hồ sơ tại quầy
              </Button>
            )}
          </div>
        )}
        {items.length > 0 && (
          <>
            <p className="mb-2 text-xs text-(--ws-ink-3)">
              {total > items.length ? `Đang hiển thị ${items.length} / ${total} kết quả, hãy thu hẹp từ khóa.` : `${total} hồ sơ`}
            </p>
            <ul className="space-y-2">
              {items.map((item) => (
                <li key={item.customerId}>
                  <CustomerRow item={item} onOpen={() => onOpenCustomer(item.customerId)} />
                </li>
              ))}
            </ul>
            {lookup.data && lookup.data.totalPages > 1 && (
              <div className="mt-3">
                <Pager data={lookup.data} noun="hồ sơ" onPage={setPage} pinned={false} />
              </div>
            )}
          </>
        )}
      </div>
    </section>
  );
}

function CustomerRow({ item, onOpen }: { item: CustomerSearchItem; onOpen: () => void }) {
  return (
    <div className="rounded-lg border border-(--ws-line) p-3 hover:border-(--ws-accent)">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="truncate font-semibold">{item.fullName}</p>
          <p className="text-xs text-(--ws-ink-2)">
            {item.phone ?? 'Chưa có SĐT'} · {item.maskedEmail ?? 'Chưa có email'} · {CHANNEL_LABEL[item.createdChannel]}
            {item.hasAccount && ' · có tài khoản'}
          </p>
        </div>
        {/* Cùng SĐT có thể trùng cả họ tên: tên nút kèm email đã che để phân biệt (BR-KH-10). */}
        <Button size="sm" variant="outline" onClick={onOpen} aria-label={`Mở hồ sơ ${item.fullName}, ${item.maskedEmail ?? 'chưa có email'}`}>
          Mở hồ sơ
        </Button>
      </div>
      {item.pets.length > 0 && (
        <ul className="mt-2 flex flex-wrap gap-1" aria-label={`Thú cưng của ${item.fullName}`}>
          {item.pets.map((pet) => (
            <li
              key={pet.petId}
              className={cn('inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-xs', pet.deceased ? 'bg-(--ws-raised) text-(--ws-ink-3)' : 'bg-amber-50 text-amber-800')}
            >
              <SpeciesIcon species={pet.species} className="h-3.5 w-3.5" />
              {pet.name}
              {pet.deceased && ' (đã mất)'}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
