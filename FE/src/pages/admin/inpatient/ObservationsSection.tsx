// Chỉ số theo dõi của một ca nội trú (inpatient-v1 #9–10): bảng mới nhất trước kèm biểu đồ sinh hiệu. Chỉ thêm, không sửa / xóa; ca đã xuất viện không ghi thêm.
import { useState } from 'react';
import { Plus } from 'lucide-react';
import { CartesianGrid, Line, LineChart, ReferenceArea, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { CHART_AXIS_TICK, CHART_COLORS, CHART_GRID_STROKE, CHART_TOOLTIP_STYLE } from '@/components/charts/ChartCard';
import { EmptyRow, Field, Checkbox } from '@/components/admin/form-ui';
import { Pager } from '@/components/admin/Pager';
import { formatVnDateTime } from '@/components/appointments/format';
import { ClinicalDialog, inputClass, textareaClass } from '@/components/clinical/ClinicalDialog';
import { QueryError } from '@/components/staff/ui';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { StatusBadge } from '@/components/ui/modal-templates';
import { plainMessage, toApiError } from '@/shared/api/api-error';
import { useCreateObservation, useObservations } from '@/shared/hooks/useInpatient';
import { APPETITE_LABELS, APPETITES, INPATIENT_LIMITS, type Admission, type Appetite, type Observation } from '@/shared/types/inpatient';
import type { InpatientPermissions } from './permissions';

const PAGE_SIZE = 10;
const dash = (v: number | null | undefined) => (v == null ? '–' : String(v));

type VitalMetric = 'temp' | 'hr' | 'weight';

const VITAL_META: Record<VitalMetric, { label: string; unit: string; color: string; pick: (o: Observation) => number | null | undefined }> = {
  temp: { label: 'Nhiệt độ', unit: '°C', color: CHART_COLORS.accent, pick: (o) => o.temperatureC },
  hr: { label: 'Nhịp tim', unit: 'l/p', color: CHART_COLORS.blue, pick: (o) => o.heartRate },
  weight: { label: 'Cân nặng', unit: 'kg', color: CHART_COLORS.teal, pick: (o) => o.weightKg },
};

/** Biểu đồ sinh hiệu (cũ → mới) nâng cấp từ đường nhiệt độ; dưới 2 điểm cho mọi chỉ số thì không vẽ. */
function VitalsChart({ rows }: { rows: Observation[] }) {
  const chrono = [...rows].reverse();
  const available = (Object.keys(VITAL_META) as VitalMetric[]).filter(
    (m) => chrono.filter((o) => VITAL_META[m].pick(o) != null).length >= 2,
  );
  const [metric, setMetric] = useState<VitalMetric>('temp');

  if (available.length === 0) return null;
  const active: VitalMetric = available.includes(metric) ? metric : available[0];
  const meta = VITAL_META[active];
  const tempValues = chrono.map((o) => o.temperatureC).filter((v): v is number => v != null);
  const points = chrono
    .map((o) => {
      const value = meta.pick(o);
      if (value == null) return null;
      return {
        time: formatVnDateTime(o.createdAt),
        shortTime: formatVnDateTime(o.createdAt).split(' ').pop() ?? formatVnDateTime(o.createdAt),
        value,
        abnormal: o.abnormal,
        recordedBy: o.recordedByName,
      };
    })
    .filter((x): x is NonNullable<typeof x> => x !== null);

  const values = points.map((p) => p.value);
  const pad = active === 'temp' ? 0.4 : Math.max(1, (Math.max(...values) - Math.min(...values)) * 0.2);
  const minY = Number((Math.min(...values) - pad).toFixed(1));
  const maxY = Number((Math.max(...values) + pad).toFixed(1));
  const ariaLabel =
    tempValues.length >= 2
      ? `Biểu đồ nhiệt độ: ${tempValues.map((v) => `${v}°C`).join(', ')}`
      : `Biểu đồ ${meta.label.toLowerCase()}: ${values.map((v) => `${v}${meta.unit}`).join(', ')}`;

  return (
    <div role="img" aria-label={ariaLabel} className="mx-4 my-3 rounded-xl border border-(--border-subtle) bg-(--bg-secondary)/50 p-3">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <div className="text-xs font-semibold text-(--text-primary)">
          Diễn biến {meta.label.toLowerCase()} ({meta.unit})
          {active === 'temp' && <span className="ml-2 font-normal text-(--text-secondary)">· Vùng xanh: 38,0–39,2°C · Điểm đỏ: bất thường</span>}
        </div>
        {available.length > 1 && (
          <div className="inline-flex rounded-lg border border-(--border-color) bg-(--bg-primary) p-0.5 text-xs">
            {available.map((m) => (
              <button
                key={m}
                type="button"
                onClick={() => setMetric(m)}
                className={
                  active === m
                    ? 'rounded-md bg-(--bg-tertiary) px-2 py-0.5 font-semibold text-(--text-primary)'
                    : 'px-2 py-0.5 text-(--text-secondary) hover:text-(--text-primary)'
                }
              >
                {VITAL_META[m].label}
              </button>
            ))}
          </div>
        )}
      </div>
      <div style={{ width: '100%', height: 170 }}>
        <ResponsiveContainer width="100%" height="100%" minWidth={0} minHeight={0}>
          <LineChart data={points} margin={{ top: 8, right: 12, left: 0, bottom: 0 }}>
            <CartesianGrid stroke={CHART_GRID_STROKE} vertical={false} />
            <XAxis dataKey="shortTime" tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} />
            <YAxis domain={[minY, maxY]} tick={CHART_AXIS_TICK} tickLine={false} axisLine={false} width={44} />
            {active === 'temp' && <ReferenceArea y1={38.0} y2={39.2} fill={CHART_COLORS.emerald} fillOpacity={0.12} />}
            <Tooltip
              contentStyle={CHART_TOOLTIP_STYLE}
              formatter={(v) => [`${v ?? ''} ${meta.unit}`, meta.label]}
              labelFormatter={(_, payload) => payload?.[0]?.payload?.time ?? ''}
            />
            <Line
              type="monotone"
              dataKey="value"
              stroke={meta.color}
              strokeWidth={2.2}
              dot={(props) => {
                const { cx, cy, payload, index } = props;
                if (cx == null || cy == null) return <g key={`empty-${index}`} />;
                return (
                  <circle
                    key={`dot-${index}`}
                    cx={cx}
                    cy={cy}
                    r={payload?.abnormal ? 5 : 3.5}
                    fill={payload?.abnormal ? CHART_COLORS.danger : meta.color}
                    stroke="var(--bg-primary)"
                    strokeWidth={1.5}
                  />
                );
              }}
              activeDot={{ r: 5 }}
            />
          </LineChart>
        </ResponsiveContainer>
      </div>
    </div>
  );
}

function ObservationDialog({ admission, onClose, onDone }: { admission: Admission; onClose: () => void; onDone: (message: string) => void }) {
  const [form, setForm] = useState({ temperatureC: '', heartRate: '', respiratoryRate: '', weightKg: '', note: '' });
  const [appetite, setAppetite] = useState<Appetite | ''>('');
  const [abnormal, setAbnormal] = useState(false);
  const [error, setError] = useState('');
  const create = useCreateObservation();
  const set = (key: keyof typeof form) => (value: string) => setForm((f) => ({ ...f, [key]: value }));
  const num = (v: string) => (v.trim() === '' ? null : Number(v.replace(',', '.')));

  const submit = async () => {
    const values = { temperatureC: num(form.temperatureC), heartRate: num(form.heartRate), respiratoryRate: num(form.respiratoryRate), weightKg: num(form.weightKg) };
    if (Object.values(values).some((v) => v !== null && Number.isNaN(v))) return setError('Chỉ số phải là số.');
    if (Object.values(values).every((v) => v === null) && !appetite && !form.note.trim()) return setError('Nhập ít nhất một chỉ số, tình trạng ăn hoặc ghi chú.');
    try {
      await create.mutateAsync({ admissionId: admission.admissionId, ...values, appetite: appetite || null, note: form.note.trim() || null, abnormal });
      onDone(abnormal ? `Đã ghi chỉ số bất thường của ${admission.petName}, VET phụ trách và khách được báo.` : `Đã ghi chỉ số theo dõi của ${admission.petName}.`);
    } catch (e) {
      setError(plainMessage(toApiError(e)));
    }
  };

  const number = (key: 'temperatureC' | 'heartRate' | 'respiratoryRate' | 'weightKg', label: string) => (
    <Field label={label}>{(id) => <input id={id} inputMode="decimal" className={inputClass} value={form[key]} onChange={(e) => set(key)(e.target.value)} />}</Field>
  );

  return (
    <ClinicalDialog title="Ghi chỉ số theo dõi" description={`${admission.petName} · ${admission.code}`} onClose={onClose} onSubmit={() => void submit()} submitText="Lưu chỉ số" pending={create.isPending} error={error}>
      <div className="grid grid-cols-2 gap-3">
        {number('temperatureC', 'Nhiệt độ (°C)')}
        {number('weightKg', 'Cân nặng (kg)')}
        {number('heartRate', 'Nhịp tim (lần/phút)')}
        {number('respiratoryRate', 'Nhịp thở (lần/phút)')}
      </div>
      <Field label="Tình trạng ăn">
        {(id) => (
          <select id={id} className={inputClass} value={appetite} onChange={(e) => setAppetite(e.target.value as Appetite | '')}>
            <option value="">Không ghi</option>
            {APPETITES.map((a) => (
              <option key={a} value={a}>
                {APPETITE_LABELS[a]}
              </option>
            ))}
          </select>
        )}
      </Field>
      <Field label="Ghi chú" hint={`${form.note.length}/${INPATIENT_LIMITS.observationNote}`}>
        {(id) => <textarea id={id} rows={2} maxLength={INPATIENT_LIMITS.observationNote} className={textareaClass} value={form.note} onChange={(e) => set('note')(e.target.value)} />}
      </Field>
      <Checkbox label="Bất thường (báo VET phụ trách và khách)" checked={abnormal} onChange={setAbnormal} />
    </ClinicalDialog>
  );
}

export function ObservationsSection({ admission, perms, onNotice }: { admission: Admission; perms: InpatientPermissions; onNotice: (text: string) => void }) {
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(PAGE_SIZE);
  const [recording, setRecording] = useState(false);
  const list = useObservations(admission.admissionId, { page, size });
  const rows = list.data?.content ?? [];

  return (
    <Card className="card">
      <CardContent className="p-0">
        <div className="flex items-center justify-between gap-3 border-b border-(--border-color) px-4 py-3">
          <h2 className="text-base font-semibold text-(--text-primary)">Chỉ số theo dõi</h2>
          {admission.status === 'ADMITTED' && perms.observe && (
            <Button size="sm" onClick={() => setRecording(true)}>
              <Plus className="h-4 w-4" aria-hidden /> Ghi chỉ số
            </Button>
          )}
        </div>
        {list.isError && !list.data ? (
          <QueryError error={list.error} onRetry={() => list.refetch()} what="chỉ số theo dõi" />
        ) : (
          <>
            <VitalsChart rows={rows} />
            <table className="table" aria-label="Chỉ số theo dõi">
              <thead>
                <tr>
                  <th>Lúc ghi</th>
                  <th>Nhiệt độ</th>
                  <th>Tim</th>
                  <th>Thở</th>
                  <th>Cân (kg)</th>
                  <th>Ăn uống</th>
                  <th>Ghi chú</th>
                </tr>
              </thead>
              <tbody>
                {rows.length === 0 ? (
                  <EmptyRow colSpan={7} loading={list.isPending} />
                ) : (
                  rows.map((o) => (
                    <tr key={o.observationId}>
                      <td className="whitespace-nowrap align-top tabular-nums">
                        {formatVnDateTime(o.createdAt)}
                        <span className="block text-xs text-(--text-secondary)">{o.recordedByName}</span>
                      </td>
                      <td className="align-top tabular-nums">{dash(o.temperatureC)}</td>
                      <td className="align-top tabular-nums">{dash(o.heartRate)}</td>
                      <td className="align-top tabular-nums">{dash(o.respiratoryRate)}</td>
                      <td className="align-top tabular-nums">{dash(o.weightKg)}</td>
                      <td className="align-top">{o.appetite ? APPETITE_LABELS[o.appetite] : '–'}</td>
                      <td className="align-top">
                        {o.abnormal && <StatusBadge status="Bất thường" variant="danger" />} {o.note}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
            {list.data && (
              <Pager
                data={list.data}
                unit="lần ghi"
                pinned={false}
                size={size}
                onPage={setPage}
                onSizeChange={(s) => {
                  setSize(s);
                  setPage(0);
                }}
              />
            )}
          </>
        )}
      </CardContent>
      {recording && (
        <ObservationDialog
          admission={admission}
          onClose={() => setRecording(false)}
          onDone={(text) => {
            setRecording(false);
            onNotice(text);
          }}
        />
      )}
    </Card>
  );
}
