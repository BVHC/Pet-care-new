// Báo cáo #5 Tỷ lệ quay lại tái chủng theo loại vaccine (BR-BC-04): đã quay lại / đến hạn.
import { Bar, BarChart, CartesianGrid, Legend, Tooltip, XAxis, YAxis } from 'recharts';
import {
  CHART_AXIS_TICK,
  CHART_COLORS,
  CHART_GRID_STROKE,
  CHART_TOOLTIP_STYLE,
  ChartPanel,
} from '../../../components/charts/ChartCard';
import { useRevaccinationReport } from '../../../shared/hooks/useReports';
import type { ReturnRateRow } from '../../../shared/types/report';
import { ReportBody, type PeriodTabProps } from './ReportBody';
import { formatCount, formatRate } from './report-format';

function buildRevaccinationChartData(rows: ReturnRateRow[]) {
  const byType = new Map<string, { name: string; returned: number; pending: number; missed: number }>();
  for (const r of rows) {
    const entry = byType.get(r.vaccineTypeName) ?? { name: r.vaccineTypeName, returned: 0, pending: 0, missed: 0 };
    const pending = r.pendingCount ?? 0;
    const missed = Math.max(0, r.dueCount - r.returnedCount - pending);
    entry.returned += r.returnedCount;
    entry.pending += pending;
    entry.missed += missed;
    byType.set(r.vaccineTypeName, entry);
  }
  return Array.from(byType.values());
}

export function RevaccinationTab({ query, enabled, branchName }: PeriodTabProps) {
  const report = useRevaccinationReport(query, enabled);
  return (
    <ReportBody title="Tái chủng" query={report} enabled={enabled} isEmpty={(d) => d.rows.length === 0}>
      {(d) => {
        const chartData = buildRevaccinationChartData(d.rows);
        return (
          <>
            <p className="px-4 pt-1 text-sm text-(--text-secondary)">
              Đo khách quay lại tiêm đúng hạn tại hệ thống; mũi tiêm ở nơi khác không được ghi nhận.
            </p>
            {/* `pendingCount` thiếu (BE cũ) thì `undefined > 0` là false: không hiện gì thêm. */}
            {d.rows.some((r) => r.pendingCount > 0) && (
              <p className="px-4 pt-1 text-sm text-(--text-secondary)">
                Mũi chưa hết thời gian chờ quay lại vẫn nằm ở mẫu số nên tỷ lệ kỳ gần đây thấp hơn thực tế.
              </p>
            )}
            <div className="px-4 pt-3">
              <ChartPanel title="Tình trạng tái chủng theo loại vaccine" height={240}>
                <BarChart data={chartData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                  <CartesianGrid stroke={CHART_GRID_STROKE} vertical={false} />
                  <XAxis dataKey="name" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
                  <YAxis allowDecimals={false} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={40} />
                  <Tooltip contentStyle={CHART_TOOLTIP_STYLE} formatter={(v) => `${formatCount(Number(v ?? 0))} mũi`} />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                  <Bar dataKey="returned" stackId="vac" name="Đã quay lại" fill={CHART_COLORS.emerald} />
                  <Bar dataKey="pending" stackId="vac" name="Đang trong hạn chờ" fill={CHART_COLORS.amber} />
                  <Bar dataKey="missed" stackId="vac" name="Chưa quay lại / quá hạn" fill={CHART_COLORS.danger} radius={[4, 4, 0, 0]} />
                </BarChart>
              </ChartPanel>
            </div>
            <table className="table mt-3" aria-label="Tái chủng theo loại vaccine">
              <thead>
                <tr>
                  <th>Chi nhánh</th>
                  <th>Loại vaccine</th>
                  <th className="text-right!">Đã quay lại / đến hạn</th>
                  <th className="text-right!">Tỷ lệ quay lại</th>
                </tr>
              </thead>
              <tbody>
                {d.rows.map((r) => (
                  <tr key={`${r.branchId}-${r.vaccineTypeId}`}>
                    <td className="font-medium">{branchName(r.branchId)}</td>
                    <td>{r.vaccineTypeName}</td>
                    <td className="text-right tabular-nums">
                      {formatCount(r.returnedCount)} / {formatCount(r.dueCount)}
                      {r.pendingCount > 0 && (
                        <span className="block text-xs text-(--text-tertiary)">
                          còn {formatCount(r.pendingCount)} mũi đang trong thời gian chờ quay lại
                        </span>
                      )}
                    </td>
                    <td className="text-right font-semibold tabular-nums">{formatRate(r.rate, r.dueCount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </>
        );
      }}
    </ReportBody>
  );
}
