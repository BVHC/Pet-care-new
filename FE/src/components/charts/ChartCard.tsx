import type { CSSProperties, ReactElement } from 'react';
import { ResponsiveContainer } from 'recharts';
import { cn } from '@/lib/utils';

export const CHART_COLORS = {
  teal: '#0d9488',
  accent: '#a43324',
  amber: '#d97706',
  violet: '#7c3aed',
  emerald: '#059669',
  blue: '#2563eb',
  danger: '#dc2626',
  slate: '#64748b',
} as const;

export const SOURCE_COLORS = {
  VISIT: CHART_COLORS.teal,
  RETAIL: CHART_COLORS.accent,
  BOARDING: CHART_COLORS.amber,
} as const;

export const GROUP_COLORS: Record<string, string> = {
  MEDICAL: CHART_COLORS.teal,
  GROOMING: CHART_COLORS.violet,
  BOARDING: CHART_COLORS.amber,
};

export const CHART_TOOLTIP_STYLE: CSSProperties = {
  backgroundColor: 'var(--bg-elevated)',
  border: '1px solid var(--border-color)',
  borderRadius: '10px',
  color: 'var(--text-primary)',
  fontSize: '12px',
  boxShadow: '0 8px 24px -8px rgba(0, 0, 0, 0.18)',
};

export const CHART_AXIS_TICK = {
  fill: 'var(--text-secondary)',
  fontSize: 12,
};

export const CHART_GRID_STROKE = 'var(--border-subtle)';

export function formatCompactVnd(value: number): string {
  if (!Number.isFinite(value) || value === 0) return '0';
  const abs = Math.abs(value);
  if (abs >= 1_000_000) {
    const tr = value / 1_000_000;
    return `${Number.isInteger(tr) ? tr : tr.toFixed(1).replace('.', ',')} tr`;
  }
  if (abs >= 1_000) {
    return `${Math.round(value / 1_000)}k`;
  }
  return String(value);
}

interface ChartPanelProps {
  title: string;
  subtitle?: string;
  right?: ReactElement;
  height?: number;
  className?: string;
  children: ReactElement;
}

/** Khung biểu đồ dùng chung cho báo cáo, bảng điều khiển và theo dõi lâm sàng. */
export function ChartPanel({ title, subtitle, right, height = 240, className, children }: ChartPanelProps) {
  return (
    <div className={cn('rounded-xl border border-(--border-subtle) bg-(--bg-secondary)/60 p-4', className)}>
      <div className="mb-3 flex flex-wrap items-start justify-between gap-2">
        <div>
          <h3 className="text-sm font-semibold text-(--text-primary)">{title}</h3>
          {subtitle && <p className="text-xs text-(--text-secondary)">{subtitle}</p>}
        </div>
        {right}
      </div>
      <div style={{ width: '100%', height }}>
        <ResponsiveContainer width="100%" height="100%" minWidth={0} minHeight={0}>
          {children}
        </ResponsiveContainer>
      </div>
    </div>
  );
}

