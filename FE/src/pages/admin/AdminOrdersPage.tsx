/**
 * Xử lý đơn online của chi nhánh (UC65) — shop-v1 #12–19. Lễ tân xử lý, quản lý chi nhánh chỉ xem (nút thao tác ẩn).
 * Danh sách mặc định là "việc cần làm" (PAID + PROCESSING + DELIVERY_FAILED, cũ nhất trước); chọn một đơn để xem chi tiết và thao tác theo trạng thái.
 */
import { useState } from 'react';
import { Inbox, Search, X } from 'lucide-react';
import { formatVnDateTime } from '@/components/appointments/format';
import { NoticeBar, selectClass, type Notice } from '@/components/admin/form-ui';
import { QueryError, RowsSkeleton, StatePanel } from '@/components/staff/ui';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { StatusBadge } from '@/components/ui/modal-templates';
import { cn, formatCurrency } from '@/lib/utils';
import { useDebounce } from '@/shared/hooks/useDebounce';
import { useOnlineOrders } from '@/shared/hooks/useShop';
import { useAccount } from '@/shared/stores/session.store';
import {
  ONLINE_ORDER_STATUSES,
  ONLINE_ORDER_STATUS_LABELS,
  type OnlineOrderListScope,
  type OnlineOrderStatus,
} from '@/shared/types/shop';
import { OrderDetailPanel } from './orders/OrderDetailPanel';
import { Pager } from './orders/Pager';
import { ORDER_TONE } from './orders/tones';

const PAGE_SIZE = 20;

export function AdminOrdersPage() {
  const canAct = useAccount()?.role === 'RECEPTIONIST';
  const [status, setStatus] = useState<OnlineOrderStatus | ''>('');
  const [scope, setScope] = useState<OnlineOrderListScope | ''>('');
  const [searchText, setSearchText] = useState('');
  const q = useDebounce(searchText.trim(), 250);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(PAGE_SIZE);
  const [selected, setSelected] = useState<number | null>(null);
  const [notice, setNotice] = useState<Notice | null>(null);
  const list = useOnlineOrders({
    status: status || undefined,
    scope: !status && scope ? scope : undefined,
    q: q || undefined,
    page,
    size,
  });
  const data = list.data;
  // Đang chờ dữ liệu của bộ lọc mới thì bảng còn là của bộ lọc cũ.
  const stale = list.isPlaceholderData;

  const goTo = (p: number) => {
    setPage(p);
    setNotice(null);
  };

  const applyFilter = (nextStatus: OnlineOrderStatus | '', nextScope: OnlineOrderListScope | '') => {
    setStatus(nextStatus);
    setScope(nextScope);
    goTo(0);
  };

  let body;
  if (!data && list.isError) {
    body = <QueryError error={list.error} onRetry={() => list.refetch()} what="đơn online" />;
  } else if (!data) {
    body = <RowsSkeleton rows={5} />;
  } else if (data.content.length === 0) {
    const emptyTitle = q
      ? 'Không tìm thấy đơn phù hợp'
      : status === 'SHIPPED'
        ? 'Không có đơn nào đang giao'
        : scope === 'HISTORY'
          ? 'Chưa có đơn nào trong lịch sử'
          : scope === 'ALL'
            ? 'Chưa có đơn online nào'
            : status
              ? 'Không có đơn nào ở trạng thái này'
              : 'Không còn đơn nào cần xử lý';
    const emptyBody = q
      ? 'Thử tìm theo mã đơn khác hoặc mở tab Tất cả để tìm toàn bộ đơn.'
      : status || scope
        ? 'Thử chọn tab hoặc trạng thái khác.'
        : 'Đơn mới đã thanh toán sẽ xuất hiện ở đây.';
    body = (
      <StatePanel
        icon={Inbox}
        title={emptyTitle}
        body={emptyBody}
        action={
          q && scope !== 'ALL' ? (
            <Button type="button" size="sm" variant="outline" onClick={() => applyFilter('', 'ALL')}>
              Tìm trong Tất cả đơn
            </Button>
          ) : undefined
        }
      />
    );
  } else {
    body = (
      <>
        <p role="status" className="border-b border-(--border-color) px-4 py-3 text-sm text-(--text-secondary)">
          {stale ? 'Đang tải…' : `${data.totalElements} đơn`}
        </p>
        <table className={cn('table', stale && 'opacity-60')} aria-label="Danh sách đơn online" aria-busy={stale}>
          <thead>
            <tr className="[&>th]:whitespace-nowrap">
              <th>Mã đơn</th>
              <th>Đặt lúc</th>
              <th className="text-right!">Tổng tiền</th>
              <th>Trạng thái</th>
              <th className="text-right!">Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {data.content.map((o) => (
              <tr key={o.onlineOrderId} className={cn(selected === o.onlineOrderId && 'bg-(--bg-secondary)')}>
                <td className="whitespace-nowrap font-medium text-(--text-primary)">{o.code}</td>
                <td className="whitespace-nowrap tabular-nums text-(--text-secondary)">{formatVnDateTime(o.createdAt)}</td>
                <td className="text-right tabular-nums">
                  {formatCurrency(o.total)}
                  <span className="block text-xs text-(--text-tertiary)">{o.itemCount} dòng hàng</span>
                </td>
                <td className="whitespace-nowrap">
                  <div className="flex items-center gap-1.5">
                    <StatusBadge status={ONLINE_ORDER_STATUS_LABELS[o.status]} variant={ORDER_TONE[o.status]} />
                    {o.paymentMethod === 'COD' && (
                      <span className="rounded-full bg-amber-100 px-2 py-0.5 text-[11px] font-semibold text-amber-900">COD</span>
                    )}
                    {o.paymentMethod === 'VIETQR' && (
                      <span className="rounded-full bg-sky-100 px-2 py-0.5 text-[11px] font-semibold text-sky-900">VietQR</span>
                    )}
                    {o.paymentMethod === 'STRIPE' && (
                      <span className="rounded-full bg-indigo-100 px-2 py-0.5 text-[11px] font-semibold text-indigo-900">Stripe</span>
                    )}
                  </div>
                </td>
                <td className="text-right">
                  <Button size="sm" variant="outline" disabled={stale} onClick={() => setSelected(o.onlineOrderId)} aria-label={`Xem đơn ${o.code}`}>
                    Chi tiết
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        <Pager
          data={data}
          noun="đơn"
          size={size}
          onPage={goTo}
          onSizeChange={(s) => {
            setSize(s);
            goTo(0);
          }}
        />
      </>
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-(--text-primary)">Đơn online</h1>
        <p className="text-(--text-secondary)">
          Đơn khách đặt qua website tại chi nhánh: chuẩn bị hàng, bàn giao vận chuyển, cập nhật đã giao hoặc giao thất bại.
          {!canAct && ' Bạn chỉ có quyền xem.'}
        </p>
      </div>

      <Card className="card">
        <CardContent className="flex flex-wrap items-center gap-2.5 p-4">
          <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Bộ lọc nhanh đơn online">
            <Button
              type="button"
              size="sm"
              variant={!status && !scope ? 'default' : 'outline'}
              aria-pressed={!status && !scope}
              onClick={() => applyFilter('', '')}
            >
              Việc cần làm
            </Button>
            <Button
              type="button"
              size="sm"
              variant={status === 'PENDING_PAYMENT' ? 'default' : 'outline'}
              aria-pressed={status === 'PENDING_PAYMENT'}
              onClick={() => applyFilter(status === 'PENDING_PAYMENT' ? '' : 'PENDING_PAYMENT', '')}
            >
              Chờ thanh toán (VietQR)
            </Button>
            <Button
              type="button"
              size="sm"
              variant={status === 'SHIPPED' ? 'default' : 'outline'}
              aria-pressed={status === 'SHIPPED'}
              onClick={() => applyFilter('SHIPPED', '')}
            >
              Đang giao
            </Button>
            <Button
              type="button"
              size="sm"
              variant={!status && scope === 'HISTORY' ? 'default' : 'outline'}
              aria-pressed={!status && scope === 'HISTORY'}
              onClick={() => applyFilter('', 'HISTORY')}
            >
              Lịch sử
            </Button>
            <Button
              type="button"
              size="sm"
              variant={!status && scope === 'ALL' ? 'default' : 'outline'}
              aria-pressed={!status && scope === 'ALL'}
              onClick={() => applyFilter('', 'ALL')}
            >
              Tất cả
            </Button>
          </div>

          <div className="flex flex-wrap items-center gap-2 sm:ml-auto">
            <div className="relative w-full sm:w-64">
              <Search className="pointer-events-none absolute top-1/2 left-2.5 h-4 w-4 -translate-y-1/2 text-(--text-tertiary)" aria-hidden />
              <Input
                aria-label="Tìm đơn hàng"
                className="pl-8 pr-8"
                maxLength={100}
                placeholder="Tìm mã đơn, SĐT, mã vận đơn…"
                value={searchText}
                onChange={(e) => {
                  setSearchText(e.target.value);
                  goTo(0);
                }}
              />
              {searchText && (
                <button
                  type="button"
                  aria-label="Xóa từ khóa tìm đơn"
                  onClick={() => {
                    setSearchText('');
                    goTo(0);
                  }}
                  className="absolute top-1/2 right-2 -translate-y-1/2 rounded p-0.5 text-(--text-tertiary) hover:text-(--text-primary)"
                >
                  <X className="h-3.5 w-3.5" aria-hidden />
                </button>
              )}
            </div>
            <select
              aria-label="Lọc trạng thái đơn"
              className={cn(selectClass, 'w-56')}
              value={status}
              onChange={(e) => applyFilter(e.target.value as OnlineOrderStatus | '', '')}
            >
              <option value="">Việc cần làm</option>
              {ONLINE_ORDER_STATUSES.map((s) => (
                <option key={s} value={s}>
                  {ONLINE_ORDER_STATUS_LABELS[s]}
                </option>
              ))}
            </select>
          </div>
        </CardContent>
      </Card>

      <NoticeBar notice={notice} />

      <div className={cn('grid items-start gap-6', selected != null && 'grid-cols-[minmax(0,1fr)_400px]')}>
        <Card className="card">
          <CardContent className="overflow-x-auto p-0">{body}</CardContent>
        </Card>
        {selected != null && <OrderDetailPanel key={selected} onlineOrderId={selected} canAct={canAct} onClose={() => setSelected(null)} onNotice={setNotice} />}
      </div>
    </div>
  );
}
