import { useState } from 'react';
import { Bar, BarChart, CartesianGrid, Legend, Tooltip, XAxis, YAxis } from 'recharts';
import {
  CHART_AXIS_TICK,
  CHART_COLORS,
  CHART_GRID_STROKE,
  CHART_TOOLTIP_STYLE,
  ChartPanel,
} from '../../../components/charts/ChartCard';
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

  const volumeData = rows.map((r) => ({
    label: `${GROUP_LABELS[r.group]} (${r.algorithmVersion})`,
    shown: r.shown,
    clicked: r.clicked,
    addedToCart: r.group === 'PRODUCT' ? r.addedToCart : 0,
    dismissed: r.dismissed,
  }));

  const rateData = rows.map((r) => ({
    label: `${GROUP_LABELS[r.group]} (${r.algorithmVersion})`,
    ctrPct: Number((r.ctr * 100).toFixed(1)),
    cartPct: r.group === 'PRODUCT' ? Number((r.addToCartRate * 100).toFixed(1)) : 0,
    dismissPct: Number((r.dismissRate * 100).toFixed(1)),
  }));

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

      {rows.length > 0 && (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
          <ChartPanel title="Lượt tương tác gợi ý theo nhóm" className="lg:col-span-7" height={230}>
            <BarChart data={volumeData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
              <CartesianGrid stroke={CHART_GRID_STROKE} vertical={false} />
              <XAxis dataKey="label" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
              <YAxis allowDecimals={false} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={44} />
              <Tooltip contentStyle={CHART_TOOLTIP_STYLE} />
              <Legend wrapperStyle={{ fontSize: 12 }} />
              <Bar dataKey="shown" name="Hiển thị" fill={CHART_COLORS.teal} radius={[4, 4, 0, 0]} />
              <Bar dataKey="clicked" name="Lượt nhấn" fill={CHART_COLORS.blue} radius={[4, 4, 0, 0]} />
              <Bar dataKey="addedToCart" name="Thêm giỏ" fill={CHART_COLORS.amber} radius={[4, 4, 0, 0]} />
              <Bar dataKey="dismissed" name="Ẩn" fill={CHART_COLORS.danger} radius={[4, 4, 0, 0]} />
            </BarChart>
          </ChartPanel>
          <ChartPanel title="Tỷ lệ chuyển đổi (%)" className="lg:col-span-5" height={230}>
            <BarChart data={rateData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
              <CartesianGrid stroke={CHART_GRID_STROKE} vertical={false} />
              <XAxis dataKey="label" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
              <YAxis unit="%" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={44} />
              <Tooltip contentStyle={CHART_TOOLTIP_STYLE} formatter={(v) => `${v ?? 0}%`} />
              <Legend wrapperStyle={{ fontSize: 12 }} />
              <Bar dataKey="ctrPct" name="CTR" fill={CHART_COLORS.emerald} radius={[4, 4, 0, 0]} />
              <Bar dataKey="cartPct" name="Tỉ lệ thêm giỏ" fill={CHART_COLORS.amber} radius={[4, 4, 0, 0]} />
              <Bar dataKey="dismissPct" name="Tỉ lệ ẩn" fill={CHART_COLORS.danger} radius={[4, 4, 0, 0]} />
            </BarChart>
          </ChartPanel>
        </div>
      )}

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

