// Báo cáo #3 Lượt dịch vụ hoàn tất theo nhóm và theo dịch vụ (BR-BC-03).
import { Bar, BarChart, CartesianGrid, Cell, Legend, Pie, PieChart, Tooltip, XAxis, YAxis } from 'recharts';
import {
  CHART_AXIS_TICK,
  CHART_COLORS,
  CHART_GRID_STROKE,
  CHART_TOOLTIP_STYLE,
  ChartPanel,
  GROUP_COLORS,
} from '../../../components/charts/ChartCard';
import { useCompletedServicesReport } from '../../../shared/hooks/useReports';
import { QUOTA_GROUP_LABELS } from '../../../shared/types/branch';
import type { ReportServiceGroup, ServiceCountRow } from '../../../shared/types/report';
import { ReportBody, Stat, type PeriodTabProps } from './ReportBody';
import { formatCount } from './report-format';

/** Thẻ tổng chỉ theo hai nhóm có khung giờ; dòng thuộc nhóm khác (Lưu trú, nhóm lạ) chỉ hiện ở bảng. */
const GROUPS = Object.keys(QUOTA_GROUP_LABELS) as ReportServiceGroup[];
const GROUP_LABELS: Record<string, string> = { ...QUOTA_GROUP_LABELS, BOARDING: 'Lưu trú' };
/** Nhóm chưa có nhãn thì hiện nguyên mã nhóm, không để ô trống. */
const groupLabel = (group: string) => GROUP_LABELS[group] ?? group;

function buildServicesChartData(rows: ServiceCountRow[]) {
  const byService = new Map<string, { name: string; count: number; serviceGroup: string }>();
  const byGroup = new Map<string, { key: string; name: string; value: number; color: string }>();

  for (const r of rows) {
    const svc = byService.get(r.serviceName) ?? { name: r.serviceName, count: 0, serviceGroup: r.serviceGroup };
    svc.count += r.count;
    byService.set(r.serviceName, svc);

    const grp = byGroup.get(r.serviceGroup) ?? {
      key: r.serviceGroup,
      name: groupLabel(r.serviceGroup),
      value: 0,
      color: GROUP_COLORS[r.serviceGroup] ?? CHART_COLORS.slate,
    };
    grp.value += r.count;
    byGroup.set(r.serviceGroup, grp);
  }

  const topServices = Array.from(byService.values())
    .sort((a, b) => b.count - a.count)
    .slice(0, 8);
  const groupData = Array.from(byGroup.values()).filter((g) => g.value > 0);
  return { topServices, groupData };
}

export function ServicesTab({ query, enabled, branchName }: PeriodTabProps) {
  const report = useCompletedServicesReport(query, enabled);
  return (
    <ReportBody title="Lượt dịch vụ hoàn tất" query={report} enabled={enabled} isEmpty={(d) => d.rows.length === 0}>
      {(d) => {
        const { topServices, groupData } = buildServicesChartData(d.rows);
        return (
          <>
            <p className="px-4 pt-1 text-sm text-(--text-secondary)">
              Số dòng dịch vụ của các lượt khám đã hoàn tất trong kỳ (tính theo lúc hoàn tất lượt khám), kể cả Order chưa thu tiền hoặc bị hủy vì khách không thanh
              toán; không cộng số lượng.
            </p>
            <div className="grid grid-cols-2 gap-4 p-4">
              {GROUPS.map((g) => (
                <Stat
                  key={g}
                  label={`Nhóm ${groupLabel(g)}`}
                  value={formatCount(d.rows.filter((r) => r.serviceGroup === g).reduce((sum, r) => sum + r.count, 0))}
                />
              ))}
            </div>
            <div className="grid grid-cols-1 gap-4 px-4 pb-4 lg:grid-cols-12">
              <ChartPanel title="Top dịch vụ theo lượt hoàn tất" className="lg:col-span-7" height={240}>
                <BarChart data={topServices} layout="vertical" margin={{ top: 4, right: 16, left: 8, bottom: 0 }}>
                  <CartesianGrid stroke={CHART_GRID_STROKE} horizontal={false} />
                  <XAxis type="number" allowDecimals={false} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
                  <YAxis type="category" dataKey="name" width={135} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
                  <Tooltip
                    contentStyle={CHART_TOOLTIP_STYLE}
                    formatter={(value) => [`${formatCount(Number(value ?? 0))} lượt`, 'Hoàn tất']}
                  />
                  <Bar dataKey="count" name="Số lượt" radius={[0, 4, 4, 0]}>
                    {topServices.map((entry) => (
                      <Cell key={entry.name} fill={GROUP_COLORS[entry.serviceGroup] ?? CHART_COLORS.teal} />
                    ))}
                  </Bar>
                </BarChart>
              </ChartPanel>
              <ChartPanel title="Cơ cấu theo nhóm dịch vụ" className="lg:col-span-5" height={240}>
                <PieChart>
                  <Pie
                    data={groupData}
                    dataKey="value"
                    nameKey="name"
                    cx="50%"
                    cy="46%"
                    innerRadius={48}
                    outerRadius={76}
                    paddingAngle={3}
                  >
                    {groupData.map((entry) => (
                      <Cell key={entry.key} fill={entry.color} />
                    ))}
                  </Pie>
                  <Tooltip
                    contentStyle={CHART_TOOLTIP_STYLE}
                    formatter={(value) => `${formatCount(Number(value ?? 0))} lượt`}
                  />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                </PieChart>
              </ChartPanel>
            </div>
            <table className="table" aria-label="Lượt dịch vụ theo dịch vụ">
              <thead>
                <tr>
                  <th>Chi nhánh</th>
                  <th>Nhóm</th>
                  <th>Dịch vụ</th>
                  <th className="text-right!">Số lượt</th>
                </tr>
              </thead>
              <tbody>
                {d.rows.map((r) => (
                  <tr key={`${r.branchId}-${r.serviceId}`}>
                    <td className="font-medium">{branchName(r.branchId)}</td>
                    <td>{groupLabel(r.serviceGroup)}</td>
                    <td>{r.serviceName}</td>
                    <td className="text-right tabular-nums">{formatCount(r.count)}</td>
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
