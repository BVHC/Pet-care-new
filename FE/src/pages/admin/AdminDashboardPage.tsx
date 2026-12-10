import { useState, type ElementType } from 'react';
import { Link } from 'react-router-dom';
import { Bar, BarChart, CartesianGrid, Cell, Legend, Pie, PieChart, Tooltip, XAxis, YAxis } from 'recharts';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import {
  CHART_AXIS_TICK,
  CHART_GRID_STROKE,
  CHART_TOOLTIP_STYLE,
  ChartPanel,
  SOURCE_COLORS,
  formatCompactVnd,
} from '../../components/charts/ChartCard';
import { SOURCE_LABELS, presetPeriod } from './reports/report-format';
import type { ReportSource, RevenueReport } from '../../shared/types/report';
import { useAccount } from '../../shared/stores/session.store';
import { cn, formatCurrency } from '../../lib/utils';
import {
  Calendar, Clock, ConciergeBell, DollarSign, RotateCw, Scissors, Stethoscope, Wallet,
} from 'lucide-react';
import { rolesForPath } from '../../shared/constants/staff-menu';
import {
  WORKSPACE_LABELS, WORKSPACE_PATHS, getAccessibleWorkspaces, type Workspace,
} from '../../shared/constants/workspaces';
import { ORDER_READERS, usePendingSalesOrders } from '../../shared/hooks/usePendingSalesOrders';
import { useRevenueReport } from '../../shared/hooks/useReports';
import { useVisitQueue } from '../../shared/hooks/useVisits';
import { VISIT_GROUP_LABELS, visitPermissions, type Visit, type VisitServiceGroup } from '../../shared/types/visit';
import { errorMessage } from '../../shared/utils/error-message';
import { vnDate } from '../../shared/utils/vn-time';

const GROUP_BAR: Record<VisitServiceGroup, string> = { MEDICAL: 'bg-teal-600', GROOMING: 'bg-purple-500' };

const WORKSPACE_ICON: Record<Exclude<Workspace, 'admin'>, typeof ConciergeBell> = {
  reception: ConciergeBell,
  doctor: Stethoscope,
  grooming: Scissors,
};

/** Báo cáo doanh thu (report-v1 #1) mở cho ai thì "Đã thu hôm nay" hiện cho người đó: theo mục menu Báo cáo (UC89). */
const REPORTS_PATH = '/admin/reports';

interface Stat {
  label: string;
  /** `undefined` = đang tải. */
  value: string | number | undefined;
  icon: ElementType;
  color: 'blue' | 'green' | 'amber' | 'red';
  error: unknown;
  retry: () => void;
}

/**
 * Bảng điều khiển (T49): mỗi số liệu chỉ hiện cho vai trò mà endpoint hợp đồng cho phép, để tải trang không bắn request bị 403.
 * - Hàng đợi chi nhánh (visit-v1 #2): BRANCH_MANAGER, RECEPTIONIST, VET, CARETAKER → lượt tiếp nhận, đang chờ / đang làm, nhóm dịch vụ.
 * - Order PENDING (sales-v1 #2): cùng bốn vai trò → đơn chờ thu tiền.
 * - Doanh thu theo kỳ (report-v1 #1): SUPER_MANAGER (toàn chuỗi), BRANCH_MANAGER (chi nhánh mình) → đã thu hôm nay.
 * Mỗi số liệu hỏng riêng: thẻ đó hiện "–" kèm Thử lại, các thẻ khác vẫn chạy. Nhật ký hoạt động không có nguồn hợp đồng nên đã bỏ.
 */
export function AdminDashboardPage() {
  const account = useAccount();
  const role = account?.role;
  const canQueue = visitPermissions(role).queue;
  const canPending = role != null && ORDER_READERS.includes(role);
  const canRevenue = role != null && rolesForPath(REPORTS_PATH).includes(role);

  const [chartPeriod, setChartPeriod] = useState<'today' | '30d'>('today');
  const today = vnDate();
  const last30 = presetPeriod('last30', today);
  // `date` = ngày check-in theo giờ Việt Nam, mọi trạng thái; không `date` = lượt chưa kết thúc của mọi ngày (cùng khóa với thanh bên nên dùng chung một lần tải).
  const todayVisits = useVisitQueue({ date: today }, canQueue);
  const openVisits = useVisitQueue({}, canQueue);
  const pending = usePendingSalesOrders(canPending);
  const revenue = useRevenueReport({ from: today, to: today }, canRevenue);
  const monthRevenue = useRevenueReport(last30, canRevenue && chartPeriod === '30d');
  const activeRevenue = chartPeriod === 'today' ? revenue : monthRevenue;

  const countOpen = (status: 'WAITING' | 'IN_PROGRESS') => openVisits.data?.filter((v) => v.status === status).length ?? 0;

  const stats: Stat[] = [];
  if (canQueue) {
    stats.push({
      label: 'Lượt tiếp nhận hôm nay', value: todayVisits.data?.length, icon: Calendar, color: 'blue',
      error: todayVisits.error, retry: () => void todayVisits.refetch(),
    });
  }
  if (canRevenue) {
    stats.push({
      label: role === 'SUPER_MANAGER' ? 'Đã thu hôm nay (toàn chuỗi)' : 'Đã thu hôm nay',
      value: revenue.data && formatCurrency(revenue.data.totalAmount), icon: DollarSign, color: 'green',
      error: revenue.error, retry: () => void revenue.refetch(),
    });
  }
  if (canQueue) {
    stats.push({
      label: 'Đang chờ / đang làm', value: openVisits.data && `${countOpen('WAITING')} / ${countOpen('IN_PROGRESS')}`, icon: Clock, color: 'amber',
      error: openVisits.error, retry: () => void openVisits.refetch(),
    });
  }
  if (canPending) {
    stats.push({
      label: 'Đơn chờ thu tiền', value: pending.data?.length, icon: Wallet, color: 'red',
      error: pending.error, retry: () => void pending.refetch(),
    });
  }

  const refreshing = [todayVisits, openVisits, pending, revenue].some((q) => q.isFetching && !q.isLoading);
  const workspaces = (account ? getAccessibleWorkspaces(account.role) : []).filter(
    (ws): ws is Exclude<Workspace, 'admin'> => ws !== 'admin',
  );

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold text-(--text-primary)">Bảng điều khiển</h1>
          <p className="text-(--text-secondary)">
            {role === 'SUPER_MANAGER'
              ? 'Doanh thu hôm nay của toàn chuỗi.'
              : 'Số liệu hôm nay của chi nhánh; hàng đợi và đơn chờ thu tự cập nhật.'}
          </p>
        </div>
        {refreshing && (
          <span className="flex items-center gap-1.5 text-xs text-(--text-tertiary)">
            <RotateCw className="h-3.5 w-3.5 animate-spin" aria-hidden /> Đang cập nhật
          </span>
        )}
      </div>

      {stats.length > 0 && (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {stats.map((stat) => (
            <Card key={stat.label} className="card-kpi">
              <CardContent className="p-5">
                <div className="flex items-center gap-4">
                  <div
                    className={cn(
                      'flex h-12 w-12 items-center justify-center rounded-xl',
                      stat.color === 'blue' && 'bg-blue-100',
                      stat.color === 'green' && 'bg-green-100',
                      stat.color === 'amber' && 'bg-amber-100',
                      stat.color === 'red' && 'bg-red-100',
                    )}
                  >
                    <stat.icon
                      className={cn(
                        'h-6 w-6',
                        stat.color === 'blue' && 'text-blue-600',
                        stat.color === 'green' && 'text-green-600',
                        stat.color === 'amber' && 'text-amber-600',
                        stat.color === 'red' && 'text-red-600',
                      )}
                    />
                  </div>
                  <div className="min-w-0 flex-1">
                    {stat.error != null ? (
                      <p className="text-2xl font-semibold text-(--text-tertiary)" title={errorMessage(stat.error)}>–</p>
                    ) : stat.value === undefined ? (
                      <span className="ws-skel block h-7 w-16" aria-label="Đang tải" />
                    ) : (
                      <p className="text-2xl font-semibold tabular-nums text-(--text-primary)">{stat.value}</p>
                    )}
                    <p className="text-sm text-(--text-secondary)">{stat.label}</p>
                    {stat.error != null && (
                      <p role="alert" className="text-xs text-red-700">
                        Không tải được.{' '}
                        <button type="button" className="font-semibold underline" onClick={stat.retry}>
                          Thử lại
                        </button>
                      </p>
                    )}
                  </div>
                </div>
              </CardContent>
            </Card>
          ))}
        </div>
      )}

      {canRevenue && activeRevenue.data && (
        <RevenueOverviewCard
          data={activeRevenue.data}
          period={chartPeriod}
          onPeriodChange={setChartPeriod}
          isSuper={role === 'SUPER_MANAGER'}
        />
      )}

      {(canQueue || workspaces.length > 0) && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          {canQueue && <ServiceGroupCard visits={todayVisits.data} error={todayVisits.error} retry={() => void todayVisits.refetch()} />}

          {workspaces.length > 0 && (
            <Card className="card">
              <CardHeader className="pb-3">
                <CardTitle className="text-base font-semibold">Mở bàn làm việc</CardTitle>
              </CardHeader>
              <CardContent>
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  {workspaces.map((ws) => {
                    const Icon = WORKSPACE_ICON[ws];
                    return (
                      <Link
                        key={ws}
                        to={WORKSPACE_PATHS[ws]}
                        className="flex items-center gap-3 rounded-xl bg-(--bg-secondary) p-4 transition-colors hover:bg-(--bg-tertiary)"
                      >
                        <span className="ws-swatch" data-zone={ws} aria-hidden>
                          <Icon className="h-4 w-4" />
                        </span>
                        <span className="text-sm font-medium text-(--text-primary)">{WORKSPACE_LABELS[ws]}</span>
                      </Link>
                    );
                  })}
                </div>
              </CardContent>
            </Card>
          )}
        </div>
      )}
    </div>
  );
}

function RevenueOverviewCard({
  data,
  period,
  onPeriodChange,
  isSuper,
}: {
  data: RevenueReport;
  period: 'today' | '30d';
  onPeriodChange: (p: 'today' | '30d') => void;
  isSuper: boolean;
}) {
  const sources: ReportSource[] = ['VISIT', 'RETAIL', 'BOARDING'];
  const byBranch = new Map<string, { branch: string; VISIT: number; RETAIL: number; BOARDING: number }>();
  const bySource: Record<ReportSource, number> = { VISIT: 0, RETAIL: 0, BOARDING: 0 };

  for (const r of data.rows) {
    const label = r.branchName || `Chi nhánh #${r.branchId}`;
    const entry = byBranch.get(label) ?? { branch: label, VISIT: 0, RETAIL: 0, BOARDING: 0 };
    entry[r.source] += r.amount;
    byBranch.set(label, entry);
    bySource[r.source] += r.amount;
  }

  const branchData = Array.from(byBranch.values());
  const sourceData = sources.filter((s) => bySource[s] > 0).map((s) => ({
    key: s,
    name: SOURCE_LABELS[s],
    value: bySource[s],
    color: SOURCE_COLORS[s],
  }));

  return (
    <Card className="card">
      <CardHeader className="flex flex-row flex-wrap items-center justify-between gap-3 pb-3">
        <div>
          <CardTitle className="text-base font-semibold">
            {isSuper ? 'Tổng quan doanh thu toàn chuỗi' : 'Tổng quan doanh thu chi nhánh'}
          </CardTitle>
          <p className="text-xs text-(--text-secondary)">
            Tổng cộng: <span className="font-semibold tabular-nums text-(--text-primary)">{formatCurrency(data.totalAmount)}</span>
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex rounded-lg border border-(--border-color) bg-(--bg-secondary) p-0.5 text-xs">
            {(
              [
                ['today', 'Hôm nay'],
                ['30d', '30 ngày qua'],
              ] as const
            ).map(([key, label]) => (
              <button
                key={key}
                type="button"
                onClick={() => onPeriodChange(key)}
                className={cn(
                  'rounded-md px-2.5 py-1 font-medium transition-colors',
                  period === key ? 'bg-(--bg-primary) text-(--text-primary) shadow-xs' : 'text-(--text-secondary) hover:text-(--text-primary)',
                )}
              >
                {label}
              </button>
            ))}
          </div>
          <Link to={REPORTS_PATH} className="text-xs font-semibold text-accent hover:underline">
            Báo cáo chi tiết →
          </Link>
        </div>
      </CardHeader>
      <CardContent>
        {data.rows.length === 0 ? (
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-dashed border-(--border-color) px-4 py-6 text-sm text-(--text-secondary)">
            <span>Chưa có doanh thu phát sinh trong kỳ này.</span>
            {period === 'today' && (
              <button type="button" onClick={() => onPeriodChange('30d')} className="font-semibold text-accent hover:underline">
                Xem 30 ngày qua
              </button>
            )}
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
            <ChartPanel title="Doanh thu theo chi nhánh & nguồn" className="lg:col-span-7" height={220}>
              <BarChart data={branchData} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                <CartesianGrid stroke={CHART_GRID_STROKE} vertical={false} />
                <XAxis dataKey="branch" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
                <YAxis tickFormatter={formatCompactVnd} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={54} />
                <Tooltip contentStyle={CHART_TOOLTIP_STYLE} formatter={(v) => formatCurrency(Number(v ?? 0))} />
                <Legend wrapperStyle={{ fontSize: 12 }} />
                {sources.map((s) => (
                  <Bar key={s} dataKey={s} stackId="rev" name={SOURCE_LABELS[s]} fill={SOURCE_COLORS[s]} radius={s === 'BOARDING' ? [4, 4, 0, 0] : [0, 0, 0, 0]} />
                ))}
              </BarChart>
            </ChartPanel>
            <ChartPanel title="Tỷ trọng nguồn thu" className="lg:col-span-5" height={220}>
              <PieChart>
                <Pie data={sourceData} dataKey="value" nameKey="name" cx="50%" cy="46%" innerRadius={46} outerRadius={72} paddingAngle={3}>
                  {sourceData.map((entry) => (
                    <Cell key={entry.key} fill={entry.color} />
                  ))}
                </Pie>
                <Tooltip contentStyle={CHART_TOOLTIP_STYLE} formatter={(v) => formatCurrency(Number(v ?? 0))} />
                <Legend wrapperStyle={{ fontSize: 12 }} />
              </PieChart>
            </ChartPanel>
          </div>
        )}
      </CardContent>
    </Card>
  );
}

/** Lượt hôm nay theo nhóm dịch vụ của Visit (MEDICAL / GROOMING); lượt đã hủy không tính vào dịch vụ đã dùng. */
function ServiceGroupCard({ visits, error, retry }: { visits: Visit[] | undefined; error: unknown; retry: () => void }) {
  const byGroup: Record<VisitServiceGroup, number> = { MEDICAL: 0, GROOMING: 0 };
  visits?.filter((v) => v.status !== 'CANCELLED').forEach((v) => { byGroup[v.serviceGroup] += 1; });
  const total = byGroup.MEDICAL + byGroup.GROOMING;

  return (
    <>
      <Card className="card">
        <CardHeader className="pb-3">
          <CardTitle className="text-base font-semibold">Dịch vụ hôm nay</CardTitle>
        </CardHeader>
        <CardContent>
          {error != null ? (
            <p role="alert" className="text-sm text-red-700" title={errorMessage(error)}>
              Không tải được.{' '}
              <button type="button" className="font-semibold underline" onClick={retry}>
                Thử lại
              </button>
            </p>
          ) : visits && total === 0 ? (
            <p className="text-sm text-(--text-secondary)">Chưa có lượt nào hôm nay.</p>
          ) : (
            <div className="space-y-4">
              {(Object.keys(VISIT_GROUP_LABELS) as VisitServiceGroup[]).map((group) => (
                <div key={group}>
                  <div className="mb-1.5 flex justify-between text-sm">
                    <span className="text-(--text-primary)">{VISIT_GROUP_LABELS[group]}</span>
                    <span className="font-medium tabular-nums text-(--text-secondary)">{visits ? `${byGroup[group]} lượt` : '…'}</span>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-(--bg-tertiary)">
                    <div
                      className={cn('h-full rounded-full transition-[width]', GROUP_BAR[group])}
                      style={{ width: visits && total ? `${(byGroup[group] / total) * 100}%` : '0%' }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </CardContent>
      </Card>
    </>
  );
}
