import { useState } from 'react';
import { Card, CardContent } from '../../../components/ui/card';
import { selectClass } from '../../../components/admin/form-ui';
import { cn } from '../../../lib/utils';
import { plainMessage, toApiError } from '../../../shared/api/api-error';
import { useRecoStats } from '../../../shared/hooks/useAi';
import { TableState } from '../articles/TableState';
import { GROUP_LABELS } from './labels';

const DAY_OPTIONS = [7, 30, 90] as const;
const pct = (rate: number) => `${(rate * 100).toFixed(1)}%`;

/** UC92 / BR-AI-38: thống kê phản hồi gợi ý theo nhóm và phiên bản thuật toán (chỉ SUPER_MANAGER). */
export function RecoStatsTab() {
  const [days, setDays] = useState<number>(30);
  const query = useRecoStats(days);
  const rows = query.data?.rows ?? [];

  return (
    <div className="space-y-4">
      <Card className="card">
        <CardContent className="flex flex-wrap items-center gap-3 p-4">
          <label htmlFor="reco-stats-days" className="text-sm font-medium text-(--text-secondary)">
            Khoảng thời gian
          </label>
          <select
            id="reco-stats-days"
            aria-label="Khoảng thời gian"
            className={cn(selectClass, 'sm:w-48')}
            value={days}
            onChange={(e) => setDays(Number(e.target.value))}
          >
            {DAY_OPTIONS.map((d) => (
              <option key={d} value={d}>
                {d} ngày gần nhất
              </option>
            ))}
          </select>
        </CardContent>
      </Card>

      <Card className="card">
        <CardContent className="overflow-x-auto p-0">
          <table className="table" aria-label="Thống kê gợi ý">
            <thead>
              <tr>
                <th className="px-3!">Nhóm</th>
                <th className="px-3!">Phiên bản</th>
                <th className="px-3!" style={{ textAlign: 'right' }}>
                  Hiển thị
                </th>
                <th className="px-3!" style={{ textAlign: 'right' }}>
                  Lượt nhấn
                </th>
                <th className="px-3!" style={{ textAlign: 'right' }}>
                  Ẩn
                </th>
                <th className="px-3!" style={{ textAlign: 'right' }}>
                  Thêm giỏ
                </th>
                <th className="px-3!" style={{ textAlign: 'right' }}>
                  CTR
                </th>
                <th className="px-3!" style={{ textAlign: 'right' }}>
                  Tỉ lệ ẩn
                </th>
                <th className="px-3!" style={{ textAlign: 'right' }}>
                  Tỉ lệ thêm giỏ
                </th>
              </tr>
            </thead>
            <tbody>
              {rows.length ? (
                rows.map((r) => (
                  <tr key={`${r.algorithmVersion}-${r.group}`}>
                    <td className="px-3! font-medium text-(--text-primary)">{GROUP_LABELS[r.group]}</td>
                    <td className="whitespace-nowrap px-3! font-mono text-xs text-(--text-secondary)">{r.algorithmVersion}</td>
                    <td className="px-3! text-right tabular-nums">{r.shown}</td>
                    <td className="px-3! text-right tabular-nums">{r.clicked}</td>
                    <td className="px-3! text-right tabular-nums">{r.dismissed}</td>
                    <td className="px-3! text-right tabular-nums">{r.group === 'PRODUCT' ? r.addedToCart : '—'}</td>
                    <td className="px-3! text-right font-medium tabular-nums">{pct(r.ctr)}</td>
                    <td className="px-3! text-right tabular-nums">{pct(r.dismissRate)}</td>
                    <td className="px-3! text-right tabular-nums">{r.group === 'PRODUCT' ? pct(r.addToCartRate) : '—'}</td>
                  </tr>
                ))
              ) : (
                <TableState
                  colSpan={9}
                  loading={query.isLoading}
                  error={query.isError ? plainMessage(toApiError(query.error)) : undefined}
                  onRetry={() => query.refetch()}
                >
                  Chưa có dữ liệu tương tác gợi ý trong {days} ngày qua.
                </TableState>
              )}
            </tbody>
          </table>
        </CardContent>
      </Card>
    </div>
  );
}

