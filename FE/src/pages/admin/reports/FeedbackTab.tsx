// Báo cáo #7 Feedback: số lượng và điểm trung bình theo chi nhánh (BR-BC-03). Dòng không gắn chi nhánh là góp ý về website.
import { Bar, CartesianGrid, ComposedChart, Legend, Line, ReferenceLine, Tooltip, XAxis, YAxis } from 'recharts';
import {
  CHART_AXIS_TICK,
  CHART_COLORS,
  CHART_GRID_STROKE,
  CHART_TOOLTIP_STYLE,
  ChartPanel,
} from '../../../components/charts/ChartCard';
import { useFeedbackReport } from '../../../shared/hooks/useReports';
import type { FeedbackStatRow } from '../../../shared/types/report';
import { ReportBody, type PeriodTabProps } from './ReportBody';
import { formatCount, formatRating } from './report-format';

export function FeedbackTab({ query, enabled, branchName }: PeriodTabProps) {
  const report = useFeedbackReport(query, enabled);
  const label = (r: FeedbackStatRow) => r.branchName || (r.branchId == null ? 'Không gắn chi nhánh' : branchName(r.branchId));
  return (
    <ReportBody title="Feedback" query={report} enabled={enabled} isEmpty={(d) => d.rows.length === 0}>
      {(d) => {
        const chartData = d.rows.map((r) => ({
          name: label(r),
          rating: r.averageRating != null ? Number(r.averageRating.toFixed(2)) : 0,
          count: r.count,
        }));

        return (
          <>
            <div className="px-4 pt-3">
              <ChartPanel title="Điểm hài lòng trung bình và số góp ý" subtitle="Đường nét đứt xanh: ngưỡng 4,0 / 5 sao" height={230}>
                <ComposedChart data={chartData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                  <CartesianGrid stroke={CHART_GRID_STROKE} vertical={false} />
                  <XAxis dataKey="name" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
                  <YAxis yAxisId="left" domain={[0, 5]} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={36} />
                  <YAxis yAxisId="right" orientation="right" allowDecimals={false} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={36} />
                  <Tooltip contentStyle={CHART_TOOLTIP_STYLE} />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                  <ReferenceLine yAxisId="left" y={4} stroke={CHART_COLORS.emerald} strokeDasharray="4 4" />
                  <Bar yAxisId="left" dataKey="rating" name="Điểm TB (thang 5)" fill={CHART_COLORS.amber} radius={[4, 4, 0, 0]} barSize={36} />
                  <Line yAxisId="right" type="monotone" dataKey="count" name="Số góp ý" stroke={CHART_COLORS.teal} strokeWidth={2.5} dot={{ r: 4 }} />
                </ComposedChart>
              </ChartPanel>
            </div>
            <table className="table mt-3" aria-label="Feedback theo chi nhánh">
              <thead>
                <tr>
                  <th>Chi nhánh</th>
                  <th className="text-right!">Số feedback</th>
                  <th className="text-right!">Điểm trung bình</th>
                </tr>
              </thead>
              <tbody>
                {d.rows.map((r) => (
                  <tr key={r.branchId ?? 'none'}>
                    <td className="font-medium">{label(r)}</td>
                    <td className="text-right tabular-nums">{formatCount(r.count)}</td>
                    <td className="text-right tabular-nums">{formatRating(r.averageRating)}</td>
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
