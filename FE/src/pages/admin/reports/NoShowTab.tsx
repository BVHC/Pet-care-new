// Báo cáo #4 NO_SHOW và hủy muộn trên tổng lịch hẹn đến hạn trong kỳ (BR-BC-03). Tử số / mẫu số kèm phần trăm.
import { Bar, BarChart, CartesianGrid, Legend, Tooltip, XAxis, YAxis } from 'recharts';
import {
  CHART_AXIS_TICK,
  CHART_COLORS,
  CHART_GRID_STROKE,
  CHART_TOOLTIP_STYLE,
  ChartPanel,
} from '../../../components/charts/ChartCard';
import { useNoShowReport } from '../../../shared/hooks/useReports';
import { ReportBody, type PeriodTabProps } from './ReportBody';
import { formatCount, formatRate } from './report-format';

export function NoShowTab({ query, enabled, branchName }: PeriodTabProps) {
  const report = useNoShowReport(query, enabled);
  return (
    <ReportBody title="NO_SHOW và hủy muộn" query={report} enabled={enabled} isEmpty={(d) => d.rows.length === 0}>
      {(d) => {
        const chartData = d.rows.map((r) => ({
          branch: branchName(r.branchId),
          noShowPct: Number((r.noShowRate * 100).toFixed(1)),
          lateCancelPct: Number((r.lateCancelRate * 100).toFixed(1)),
        }));

        return (
          <>
            <div className="px-4 pt-3">
              <ChartPanel title="Tỷ lệ NO_SHOW và hủy muộn theo chi nhánh" height={230}>
                <BarChart data={chartData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                  <CartesianGrid stroke={CHART_GRID_STROKE} vertical={false} />
                  <XAxis dataKey="branch" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
                  <YAxis unit="%" domain={[0, 100]} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={44} />
                  <Tooltip contentStyle={CHART_TOOLTIP_STYLE} formatter={(v) => `${v ?? 0}%`} />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                  <Bar dataKey="noShowPct" name="Tỷ lệ không đến (NO_SHOW)" fill={CHART_COLORS.danger} radius={[4, 4, 0, 0]} />
                  <Bar dataKey="lateCancelPct" name="Tỷ lệ hủy muộn" fill={CHART_COLORS.amber} radius={[4, 4, 0, 0]} />
                </BarChart>
              </ChartPanel>
            </div>
            <table className="table mt-3" aria-label="NO_SHOW và hủy muộn theo chi nhánh">
              <thead>
                <tr>
                  <th>Chi nhánh</th>
                  <th className="text-right!">Lịch hẹn đến hạn</th>
                  <th className="text-right!">Không đến (NO_SHOW)</th>
                  <th className="text-right!">Tỷ lệ không đến</th>
                  <th className="text-right!">Hủy muộn</th>
                  <th className="text-right!">Tỷ lệ hủy muộn</th>
                </tr>
              </thead>
              <tbody>
                {d.rows.map((r) => (
                  <tr key={r.branchId}>
                    <td className="font-medium">{branchName(r.branchId)}</td>
                    <td className="text-right tabular-nums">{formatCount(r.dueCount)}</td>
                    <td className="text-right tabular-nums">
                      {formatCount(r.noShowCount)} / {formatCount(r.dueCount)}
                    </td>
                    <td className="text-right font-semibold tabular-nums">{formatRate(r.noShowRate, r.dueCount)}</td>
                    <td className="text-right tabular-nums">
                      {formatCount(r.lateCancelCount)} / {formatCount(r.dueCount)}
                    </td>
                    <td className="text-right font-semibold tabular-nums">{formatRate(r.lateCancelRate, r.dueCount)}</td>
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
