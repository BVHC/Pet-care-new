// T22 — UC11: Nhật ký kiểm toán. ADMIN chỉ. Lọc theo actor/action/entity/thời gian, phân trang theo BE (mới nhất trước). Tối đa 500 dòng mock.
import { useState } from 'react';
import { Card, CardContent } from '../../components/ui/card';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { Input } from '../../components/ui/input';
import { Check, Copy, Eye, Search, X } from 'lucide-react';
import { NoticeBar, selectClass } from '../../components/admin/form-ui';
import { useAuditLogs } from '../../shared/hooks/useAdminIdentity';
import type { AuditLogEntry } from '../../shared/types/identity';
import { useAccount } from '../../shared/stores/session.store';
import { plainMessage, toApiError } from '../../shared/api/api-error';
import { Pager } from '../../components/admin/Pager';

/**
 * `datetime-local` (YYYY-MM-DDTHH:mm) → date-time kèm offset giờ nghiệp vụ +07:00 (identity-v1 #36: thiếu offset → 400).
 * Không dùng toISOString(): nó hiểu giá trị theo múi giờ của trình duyệt.
 */
const withVnOffset = (local: string) => (local ? `${local.length === 16 ? `${local}:00` : local}+07:00` : undefined);

const PAGE_SIZE = 50; // BE mặc định 20, kẹp 1–100

/**
 * Loại đối tượng = TÊN BẢNG mà BE ghi vào `audit_logs.entity_type`, so khớp ĐÚNG. Đủ mọi `.entity("<bảng>", id)` của BE
 * (grep ngày 27/10/2026); BE thêm nơi ghi audit mới thì thêm bảng vào đây.
 */
const ENTITY_TYPES: { value: string; label: string }[] = [
  { value: 'accounts', label: 'Tài khoản (accounts)' },
  { value: 'system_configs', label: 'Tham số hệ thống (system_configs)' },
  { value: 'notification_templates', label: 'Mẫu thông báo (notification_templates)' },
  { value: 'customers', label: 'Hồ sơ khách (customers)' },
  { value: 'pets', label: 'Thú cưng (pets)' },
  { value: 'booking_restrictions', label: 'Hạn chế đặt online (booking_restrictions)' },
  { value: 'products', label: 'Sản phẩm (products)' },
  { value: 'services', label: 'Dịch vụ (services)' },
  { value: 'stock_receipts', label: 'Phiếu nhập kho (stock_receipts)' },
  { value: 'stock_adjustments', label: 'Phiếu điều chỉnh kho (stock_adjustments)' },
  { value: 'orders', label: 'Đơn hàng (orders)' },
  { value: 'cashier_shifts', label: 'Ca thu ngân (cashier_shifts)' },
  { value: 'visits', label: 'Lượt tiếp nhận (visits)' },
  { value: 'medical_records', label: 'Bệnh án (medical_records)' },
  { value: 'medical_record_addenda', label: 'Bản bổ sung bệnh án (medical_record_addenda)' },
  { value: 'prescription_items', label: 'Dòng đơn thuốc (prescription_items)' },
];

/**
 * Mã hành động BE đang ghi (`*AuditActions` + `QtAuditActions`, 1/11/2026), chỉ để GỢI Ý: ô nhập vẫn tự do vì BE so khớp ĐÚNG
 * chuỗi, không phải tiền tố, và hiếm khi có mã mới.
 */
const AUDIT_ACTIONS = [
  'STAFF_CREATED', 'STAFF_ROLE_CHANGED', 'STAFF_TRANSFERRED', 'STAFF_DISABLED', 'STAFF_REACTIVATED', 'STAFF_INITIAL_PASSWORD_RESENT',
  'STAFF_EMAIL_CHANGED', 'STAFF_ACTION_DENIED', 'ACCOUNT_LOCKED', 'ACCOUNT_UNLOCKED', 'ACCOUNT_TEMPORARILY_LOCKED', 'LOGIN_SUCCEEDED',
  'LOGIN_FAILED', 'CUSTOMER_PROFILE_LINKED', 'SYSTEM_CONFIG_UPDATED', 'NOTIFICATION_TEMPLATE_UPDATED', 'NOTIFICATION_TEMPLATE_RESTORED',
  'BOOKING_RESTRICTION_LIFTED', 'PRICE_CHANGED', 'PET_OWNER_TRANSFERRED', 'STOCK_RECEIPT_CANCELLED', 'STOCK_ADJUSTED', 'ORDER_PAID',
  'ORDER_CANCELLED_UNPAID', 'ORDER_CHECKOUT_ABORTED', 'CASHIER_SHIFT_RECONCILED', 'VISIT_REASSIGNED', 'MEDICAL_RECORD_UPDATED', 'MEDICAL_RECORD_ADDENDUM_ADDED',
  'PRESCRIPTION_ITEM_ADDED', 'PRESCRIPTION_ITEM_REMOVED',
];

function formatAuditValue(val: unknown): string {
  if (val === undefined) return '—';
  if (val === null) return 'null';
  if (typeof val === 'object') return JSON.stringify(val, null, 2);
  return String(val);
}

function AuditDiffDialog({ entry, onClose }: { entry: AuditLogEntry | null; onClose: () => void }) {
  const [copied, setCopied] = useState(false);
  if (!entry) return null;

  const before = entry.beforeData ?? null;
  const after = entry.afterData ?? null;
  const keys = Array.from(new Set([...(before ? Object.keys(before) : []), ...(after ? Object.keys(after) : [])]));
  const rawJson = JSON.stringify({ before, after }, null, 2);

  const copyJson = async () => {
    try {
      await navigator.clipboard?.writeText(rawJson);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1500);
    } catch {
      // clipboard bị chặn trong HTTP/test
    }
  };

  return (
    <Dialog open={!!entry} onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[88dvh] overflow-y-auto rounded-2xl border border-(--border-color) bg-(--bg-primary) text-(--text-primary) shadow-2xl sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>Chi tiết thay đổi #{entry.id}</DialogTitle>
          <DialogDescription>
            {entry.action} · {entry.entityType ?? '—'}
            {entry.entityId != null ? ` #${entry.entityId}` : ''} · {new Date(entry.createdAt).toLocaleString('vi-VN')}
          </DialogDescription>
        </DialogHeader>

        <div className="space-y-4 text-sm">
          <dl className="grid grid-cols-1 gap-x-4 gap-y-2 rounded-lg border border-(--border-color) bg-(--bg-secondary) p-3 text-xs sm:grid-cols-2">
            <div>
              <dt className="text-(--text-tertiary)">Người thực hiện</dt>
              <dd className="font-medium text-(--text-primary)">
                {entry.actorAccountId ? `#${entry.actorAccountId} ${entry.actorEmail ?? ''}` : 'Hệ thống'}
              </dd>
            </div>
            <div>
              <dt className="text-(--text-tertiary)">Địa chỉ IP</dt>
              <dd className="font-mono text-(--text-primary)">{entry.ipAddress ?? '—'}</dd>
            </div>
            <div className="sm:col-span-2">
              <dt className="text-(--text-tertiary)">Lý do</dt>
              <dd className="text-(--text-primary)">{entry.reason ?? '—'}</dd>
            </div>
          </dl>

          {keys.length > 0 && (
            <div className="overflow-x-auto rounded-lg border border-(--border-color)">
              <table className="w-full border-collapse text-xs">
                <thead className="bg-(--bg-secondary) text-left text-(--text-secondary)">
                  <tr>
                    <th className="border-b border-(--border-color) px-3 py-2 font-semibold">Trường</th>
                    <th className="border-b border-(--border-color) px-3 py-2 font-semibold">Trước (Before)</th>
                    <th className="border-b border-(--border-color) px-3 py-2 font-semibold">Sau (After)</th>
                  </tr>
                </thead>
                <tbody className="bg-(--bg-primary)">
                  {keys.map((k) => {
                    const bVal = before ? before[k] : undefined;
                    const aVal = after ? after[k] : undefined;
                    const changed = JSON.stringify(bVal) !== JSON.stringify(aVal);
                    return (
                      <tr key={k} className="border-b border-(--border-subtle) last:border-none align-top">
                        <td className="px-3 py-2 font-mono font-medium whitespace-nowrap text-(--text-primary)">{k}</td>
                        <td className="px-3 py-2 font-mono whitespace-pre-wrap break-all text-red-700 dark:text-red-400">{formatAuditValue(bVal)}</td>
                        <td className={`px-3 py-2 font-mono whitespace-pre-wrap break-all ${changed ? 'font-medium text-emerald-700 dark:text-emerald-400' : 'text-(--text-secondary)'}`}>
                          {formatAuditValue(aVal)}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}

          <div>
            <div className="mb-1.5 flex items-center justify-between">
              <span className="text-xs font-semibold text-(--text-secondary)">Dữ liệu JSON gốc</span>
              <Button type="button" size="sm" variant="outline" onClick={() => void copyJson()}>
                {copied ? <Check className="mr-1.5 h-3.5 w-3.5" /> : <Copy className="mr-1.5 h-3.5 w-3.5" />}
                {copied ? 'Đã sao chép' : 'Sao chép JSON'}
              </Button>
            </div>
            <pre className="max-h-64 overflow-auto rounded-lg border border-(--border-color) bg-(--bg-secondary) p-3 font-mono text-xs whitespace-pre-wrap break-all text-(--text-primary)">
              {rawJson}
            </pre>
          </div>
        </div>
      </DialogContent>
    </Dialog>
  );
}

export function AdminAuditPage() {
  const account = useAccount();
  const [actor, setActor] = useState('');
  const [action, setAction] = useState('');
  const [entityType, setEntityType] = useState('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [size, setSize] = useState(PAGE_SIZE);
  const [selected, setSelected] = useState<AuditLogEntry | null>(null);
  // Đổi bộ lọc thì về trang đầu (chỉnh state ngay lúc render: cách React khuyên cho state suy ra từ state khác).
  const filterKey = [actor, action, entityType, from, to].join('|');
  const [paging, setPaging] = useState({ key: filterKey, page: 0 });
  if (paging.key !== filterKey) setPaging({ key: filterKey, page: 0 });
  const page = paging.key === filterKey ? paging.page : 0;

  const params = {
    actorAccountId: actor ? Number(actor) : undefined,
    action: action || undefined,
    entityType: entityType || undefined,
    from: withVnOffset(from),
    to: withVnOffset(to),
    page,
    size,
  };
  const { data, isPending, error } = useAuditLogs(params);

  if (account?.role !== 'ADMIN') {
    return (
      <div className="space-y-4">
        <h1 className="text-2xl font-semibold text-(--text-primary)">Kiểm toán</h1>
        <NoticeBar notice={{ kind: 'error', text: 'Chỉ quản trị viên mới xem được nhật ký kiểm toán.' }} />
      </div>
    );
  }

  const list = data?.content ?? [];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-(--text-primary)">Nhật ký kiểm toán</h1>
        <p className="text-(--text-secondary)">Ghi lại mọi thao tác tạo / sửa / khóa / đổi tham số. Mỗi dòng kèm trước-sau (before / after).</p>
      </div>

      {error && <NoticeBar notice={{ kind: 'error', text: plainMessage(toApiError(error)) }} />}

      <Card className="card">
        <CardContent className="p-4 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-[120px_minmax(190px,1.1fr)_minmax(175px,1fr)_minmax(210px,1fr)_minmax(210px,1fr)_auto] gap-3">
          <div>
            <label className="text-xs text-(--text-tertiary)" htmlFor="actor-input">Mã người thực hiện</label>
            <Input id="actor-input" type="number" value={actor} onChange={(e) => setActor(e.target.value)} placeholder="VD: 2" />
          </div>
          <div>
            <label className="text-xs text-(--text-tertiary)" htmlFor="action-input">Hành động</label>
            <div className="relative">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-(--text-tertiary)" />
              <Input
                id="action-input"
                list="audit-action-options"
                value={action}
                onChange={(e) => setAction(e.target.value)}
                placeholder="VD: STAFF_CREATED"
                className="pl-10"
              />
              <datalist id="audit-action-options">
                {AUDIT_ACTIONS.map((a) => <option key={a} value={a} />)}
              </datalist>
            </div>
            <p className="mt-1 text-[11px] text-(--text-tertiary)">Nhập đúng mã hành động (không phải tiền tố); chọn từ gợi ý.</p>
          </div>
          <div>
            <label className="text-xs text-(--text-tertiary)" htmlFor="entity-select">Loại đối tượng</label>
            <select id="entity-select" className={selectClass} value={entityType} onChange={(e) => setEntityType(e.target.value)}>
              <option value="">Mọi</option>
              {ENTITY_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
            </select>
          </div>
          <div>
            <label className="text-xs text-(--text-tertiary)" htmlFor="from-input">Từ</label>
            <Input id="from-input" type="datetime-local" value={from} onChange={(e) => setFrom(e.target.value)} />
          </div>
          <div>
            <label className="text-xs text-(--text-tertiary)" htmlFor="to-input">Đến</label>
            <Input id="to-input" type="datetime-local" value={to} onChange={(e) => setTo(e.target.value)} />
          </div>
          <div className="flex items-end">
            <Button
              variant="outline"
              onClick={() => { setActor(''); setAction(''); setEntityType(''); setFrom(''); setTo(''); }}
            >
              <X className="mr-2 h-4 w-4" /> Xóa lọc
            </Button>
          </div>
        </CardContent>
      </Card>

      <Card className="card">
        <CardContent className="p-0 overflow-x-auto">
          <table className="table">
            <thead>
              <tr>
                <th>Thời điểm</th>
                <th>Người thực hiện</th>
                <th>Hành động</th>
                <th>Đối tượng</th>
                <th>Lý do</th>
                <th>Sự thay đổi</th>
              </tr>
            </thead>
            <tbody>
              {isPending && <tr><td colSpan={6} className="text-center text-(--text-tertiary) py-8">Đang tải…</td></tr>}
              {!isPending && list.length === 0 && <tr><td colSpan={6} className="text-center text-(--text-tertiary) py-8">Không có dòng nhật ký nào.</td></tr>}
              {list.map((a) => (
                <tr key={a.id}>
                  <td className="text-xs text-(--text-tertiary) whitespace-nowrap">{new Date(a.createdAt).toLocaleString('vi-VN')}</td>
                  <td className="text-xs">
                    {a.actorAccountId ? (
                      <span>#{a.actorAccountId} <span className="text-(--text-tertiary)">{a.actorEmail ?? ''}</span></span>
                    ) : (
                      <span className="text-(--text-tertiary)">hệ thống</span>
                    )}
                  </td>
                  <td><span className="rounded-full bg-(--bg-tertiary) px-2 py-0.5 text-xs font-mono">{a.action}</span></td>
                  <td className="text-xs">{a.entityType}{a.entityId ? ` #${a.entityId}` : ''}</td>
                  <td className="text-xs text-(--text-secondary)">{a.reason ?? '—'}</td>
                  <td className="text-xs font-mono text-(--text-tertiary) max-w-md">
                    {a.beforeData || a.afterData ? (
                      <button
                        type="button"
                        onClick={() => setSelected(a)}
                        aria-label={`Xem chi tiết thay đổi #${a.id}`}
                        title="Bấm để xem đầy đủ chi tiết thay đổi"
                        className="group flex w-full items-center justify-between gap-2 rounded-md px-1.5 py-1 -mx-1.5 -my-1 text-left transition-colors hover:bg-(--bg-tertiary)"
                      >
                        <span className="min-w-0 flex-1 truncate">
                          {a.beforeData && a.afterData ? (
                            <>
                              <span className="text-red-500">{Object.entries(a.beforeData).map(([k, v]) => `${k}: ${v}`).join(', ')}</span>
                              {' → '}
                              <span className="text-green-600">{Object.entries(a.afterData).map(([k, v]) => `${k}: ${v}`).join(', ')}</span>
                            </>
                          ) : a.afterData ? (
                            <span className="text-green-600">+ {Object.entries(a.afterData).map(([k, v]) => `${k}: ${v}`).join(', ')}</span>
                          ) : (
                            <span className="text-red-500">- {Object.entries(a.beforeData!).map(([k, v]) => `${k}: ${v}`).join(', ')}</span>
                          )}
                        </span>
                        <Eye className="h-3.5 w-3.5 shrink-0 text-(--text-tertiary) group-hover:text-(--color-primary)" aria-hidden />
                      </button>
                    ) : '—'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {data && (
            <Pager
              data={data}
              unit="dòng"
              size={size}
              onPage={(p) => setPaging({ key: filterKey, page: p })}
              onSizeChange={(s) => {
                setSize(s);
                setPaging({ key: filterKey, page: 0 });
              }}
            />
          )}
        </CardContent>
      </Card>
      <AuditDiffDialog entry={selected} onClose={() => setSelected(null)} />
    </div>
  );
}
