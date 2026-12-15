// Báo cáo #1 Doanh thu + #2 Thất thu (BR-BC-02) trong cùng một tab; hai khối truy vấn riêng nên một khối lỗi không che khối kia.
import { Bar, BarChart, CartesianGrid, Cell, Legend, Pie, PieChart, Tooltip, XAxis, YAxis } from 'recharts';
import {
  CHART_AXIS_TICK,
  CHART_GRID_STROKE,
  CHART_TOOLTIP_STYLE,
  ChartPanel,
  SOURCE_COLORS,
  formatCompactVnd,
} from '../../../components/charts/ChartCard';
import { formatVnDateTime } from '../../../components/appointments/format';
import { StatusBadge } from '../../../components/ui/modal-templates';
import { formatCurrency } from '../../../lib/utils';
import { useLostRevenueReport, useRevenueReport } from '../../../shared/hooks/useReports';
import type { ReportSource, RevenueRow } from '../../../shared/types/report';
import { ReportBody, Stat, type PeriodTabProps } from './ReportBody';
import { formatCount, SOURCE_LABELS } from './report-format';

const SOURCES: ReportSource[] = ['VISIT', 'RETAIL', 'BOARDING'];

function buildRevenueChartData(rows: RevenueRow[], branchName: (id: number) => string) {
  const byBranch = new Map<string, { branch: string; VISIT: number; RETAIL: number; BOARDING: number }>();
  const bySource: Record<ReportSource, number> = { VISIT: 0, RETAIL: 0, BOARDING: 0 };

  for (const r of rows) {
    const label = r.branchName || branchName(r.branchId);
    const entry = byBranch.get(label) ?? { branch: label, VISIT: 0, RETAIL: 0, BOARDING: 0 };
    entry[r.source] += r.amount;
    byBranch.set(label, entry);
    bySource[r.source] += r.amount;
  }

  const branchData = Array.from(byBranch.values());
  const sourceData = SOURCES.filter((s) => bySource[s] > 0).map((s) => ({
    key: s,
    name: SOURCE_LABELS[s],
    value: bySource[s],
    color: SOURCE_COLORS[s],
  }));

  return { branchData, sourceData };
}

export function RevenueTab({ query, enabled, branchName }: PeriodTabProps) {
  const revenue = useRevenueReport(query, enabled);
  const lost = useLostRevenueReport(query, enabled);

  return (
    <div className="space-y-4">
      <ReportBody title="Doanh thu" query={revenue} enabled={enabled} isEmpty={(d) => d.rows.length === 0}>
        {(d) => {
          const { branchData, sourceData } = buildRevenueChartData(d.rows, branchName);
          return (
            <>
              <p className="px-4 pt-1 text-sm text-(--text-secondary)">Order đã thanh toán trong kỳ, theo đơn giá lúc bán.</p>
              <div className="grid grid-cols-2 gap-4 p-4">
                <Stat label="Tổng doanh thu" value={formatCurrency(d.totalAmount)} />
                <Stat label="Số Order đã thanh toán" value={formatCount(d.rows.reduce((sum, r) => sum + r.orderCount, 0))} />
              </div>
              <div className="grid grid-cols-1 gap-4 px-4 pb-4 lg:grid-cols-12">
                <ChartPanel title="Doanh thu theo chi nhánh và nguồn" className="lg:col-span-7" height={230}>
                  <BarChart data={branchData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                    <CartesianGrid stroke={CHART_GRID_STROKE} vertical={false} />
                    <XAxis dataKey="branch" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
                    <YAxis tickFormatter={formatCompactVnd} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={56} />
                    <Tooltip
                      contentStyle={CHART_TOOLTIP_STYLE}
                      formatter={(value) => formatCurrency(Number(value ?? 0))}
                    />
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                    {SOURCES.map((s) => (
                      <Bar key={s} dataKey={s} stackId="rev" name={SOURCE_LABELS[s]} fill={SOURCE_COLORS[s]} radius={s === 'BOARDING' ? [4, 4, 0, 0] : [0, 0, 0, 0]} />
                    ))}
                  </BarChart>
                </ChartPanel>
                <ChartPanel title="Tỷ trọng theo nguồn" className="lg:col-span-5" height={230}>
                  <PieChart>
                    <Pie
                      data={sourceData}
                      dataKey="value"
                      nameKey="name"
                      cx="50%"
                      cy="46%"
                      innerRadius={48}
                      outerRadius={76}
                      paddingAngle={3}
                    >
                      {sourceData.map((entry) => (
                        <Cell key={entry.key} fill={entry.color} />
                      ))}
                    </Pie>
                    <Tooltip
                      contentStyle={CHART_TOOLTIP_STYLE}
                      formatter={(value) => formatCurrency(Number(value ?? 0))}
                    />
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                  </PieChart>
                </ChartPanel>
              </div>
              <table className="table" aria-label="Doanh thu theo chi nhánh và nguồn">
                <thead>
                  <tr>
                    <th>Chi nhánh</th>
                    <th>Nguồn</th>
                    <th className="text-right!">Số Order</th>
                    <th className="text-right!">Doanh thu</th>
                  </tr>
                </thead>
                <tbody>
                  {d.rows.map((r) => (
                    <tr key={`${r.branchId}-${r.source}`}>
                      <td className="font-medium">{r.branchName || branchName(r.branchId)}</td>
                      <td>{SOURCE_LABELS[r.source]}</td>
                      <td className="text-right tabular-nums">{formatCount(r.orderCount)}</td>
                      <td className="text-right tabular-nums">{formatCurrency(r.amount)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </>
          );
        }}
      </ReportBody>

      <ReportBody title="Thất thu" query={lost} enabled={enabled} isEmpty={(d) => d.rows.length === 0}>
        {(d) => (
          <>
            <p className="px-4 pt-1 text-sm text-(--text-secondary)">
              Order bị hủy vì khách không thanh toán. Hủy trong phiên trả thú lưu trú không tính.
            </p>
            <div className="grid grid-cols-2 gap-4 p-4">
              <Stat label="Order thất thu" value={formatCount(d.count)} />
              <Stat label="Giá trị thất thu" value={formatCurrency(d.totalAmount)} />
            </div>
            <table className="table" aria-label="Order thất thu">
              <thead>
                <tr>
                  <th>Mã Order</th>
                  <th>Chi nhánh</th>
                  <th>Nguồn</th>
                  <th className="text-right!">Số tiền</th>
                  <th>Lý do</th>
                  <th>Thời điểm hủy</th>
                </tr>
              </thead>
              <tbody>
                {d.rows.map((r) => (
                  <tr key={r.orderId}>
                    <td className="font-mono text-xs!">{r.orderCode}</td>
                    <td>{branchName(r.branchId)}</td>
                    <td>
                      <StatusBadge status={SOURCE_LABELS[r.source]} variant="neutral" />
                    </td>
                    <td className="text-right tabular-nums">{formatCurrency(r.amount)}</td>
                    <td>{r.reason || '—'}</td>
                    <td className="whitespace-nowrap text-(--text-secondary)!">{formatVnDateTime(r.cancelledAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </>
        )}
      </ReportBody>
    </div>
  );
}
