import * as React from 'react';
import { createPortal } from 'react-dom';
import { Calendar, ChevronLeft, ChevronRight, X } from 'lucide-react';
import { cn } from '@/lib/utils';
import { vnClock } from '@/shared/utils/vn-time';

const MONTHS = [
  'Tháng 1', 'Tháng 2', 'Tháng 3', 'Tháng 4', 'Tháng 5', 'Tháng 6',
  'Tháng 7', 'Tháng 8', 'Tháng 9', 'Tháng 10', 'Tháng 11', 'Tháng 12',
];
const DOW = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'];
const HOURS = Array.from({ length: 24 }, (_, i) => (i < 10 ? `0${i}` : String(i)));
const MINUTES = Array.from({ length: 60 }, (_, i) => (i < 10 ? `0${i}` : String(i)));

interface YearMonth {
  year: number;
  month: number; // 0..11
}

export interface DateInputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  mode?: 'date' | 'datetime-local';
}

const pad2 = (n: number) => (n < 10 ? `0${n}` : String(n));
const toIso = (y: number, m0: number, d: number) => `${y}-${pad2(m0 + 1)}-${pad2(d)}`;

function parseIsoParts(raw: string | undefined): { year: number; month: number; day: number } | null {
  if (!raw) return null;
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(raw);
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]) - 1;
  const day = Number(match[3]);
  const check = new Date(year, month, day);
  if (check.getFullYear() !== year || check.getMonth() !== month || check.getDate() !== day) return null;
  return { year, month, day };
}

function splitValue(raw: string, isDateTime: boolean): { datePart: string; hour: string; minute: string } {
  if (!isDateTime) {
    return { datePart: parseIsoParts(raw) ? raw : '', hour: '00', minute: '00' };
  }
  const m = /^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})/.exec(raw);
  if (!m || !parseIsoParts(m[1])) return { datePart: '', hour: '00', minute: '00' };
  return { datePart: m[1], hour: m[2], minute: m[3] };
}

function validBound(bound: string | number | undefined): string | undefined {
  if (typeof bound !== 'string') return undefined;
  const day = bound.slice(0, 10);
  return parseIsoParts(day) ? day : undefined;
}

function buildCalendarGrid({ year, month }: YearMonth): { iso: string; day: number; inMonth: boolean; dow: number }[] {
  const firstDow = (new Date(year, month, 1).getDay() + 6) % 7; // Mon=0..Sun=6
  const cells: { iso: string; day: number; inMonth: boolean; dow: number }[] = [];
  for (let i = 0; i < 42; i++) {
    const dt = new Date(year, month, 1 - firstDow + i);
    cells.push({
      iso: toIso(dt.getFullYear(), dt.getMonth(), dt.getDate()),
      day: dt.getDate(),
      inMonth: dt.getMonth() === month,
      dow: i % 7,
    });
  }
  return cells;
}

function shiftMonth({ year, month }: YearMonth, delta: number): YearMonth {
  const d = new Date(year, month + delta, 1);
  return { year: d.getFullYear(), month: d.getMonth() };
}

/**
 * Custom date / datetime picker giữ nguyên `<input type="date" | "datetime-local">` bên dưới để bảo toàn `aria-label`, `id`, form/ref
 * và Vitest (`fireEvent.change`), đồng thời thay popup trình duyệt bằng popover tiếng Việt gọn nhẹ.
 */
export const DateInput = React.forwardRef<HTMLInputElement, DateInputProps>(
  function DateInput(
    { mode = 'date', className, value, defaultValue, min, max, disabled, readOnly, required, onChange, onClick, onKeyDown, type: _type, ...rest },
    ref,
  ) {
    const isDateTime = mode === 'datetime-local';
    const popupW = isDateTime ? 304 : 284;
    const popupH = isDateTime ? 392 : 336;

    const clk = vnClock();
    const todayIso = clk.date;
    const nowHour = pad2(Math.floor(clk.minutes / 60));
    const nowMinute = pad2(clk.minutes % 60);

    const isControlled = value !== undefined;
    const [internalValue, setInternalValue] = React.useState(() => (typeof defaultValue === 'string' ? defaultValue : ''));
    const liveValue = isControlled ? (typeof value === 'string' ? value : value == null ? '' : String(value)) : internalValue;
    const { datePart, hour, minute } = splitValue(liveValue, isDateTime);

    const minIso = validBound(min);
    const maxIso = validBound(max);

    const wrapRef = React.useRef<HTMLDivElement>(null);
    const inputRef = React.useRef<HTMLInputElement | null>(null);
    const popoverRef = React.useRef<HTMLDivElement>(null);

    const mergeRef = React.useCallback(
      (node: HTMLInputElement | null) => {
        inputRef.current = node;
        if (typeof ref === 'function') ref(node);
        else if (ref) (ref as React.MutableRefObject<HTMLInputElement | null>).current = node;
      },
      [ref],
    );

    const initialYm = React.useMemo<YearMonth>(() => {
      const p = parseIsoParts(datePart) ?? parseIsoParts(todayIso)!;
      return { year: p.year, month: p.month };
    }, [datePart, todayIso]);

    const [open, setOpen] = React.useState(false);
    const [view, setView] = React.useState<YearMonth>(initialYm);
    const [pos, setPos] = React.useState<{ top: number; left: number; above: boolean }>({ top: 0, left: 0, above: false });

    React.useEffect(() => {
      const p = parseIsoParts(datePart);
      if (p) setView({ year: p.year, month: p.month });
    }, [datePart]);

    const updatePosition = React.useCallback(() => {
      const el = wrapRef.current;
      if (!el) return;
      const rect = el.getBoundingClientRect();
      const spaceBelow = window.innerHeight - rect.bottom;
      const above = spaceBelow < popupH && rect.top > popupH;
      setPos({
        top: above ? rect.top - 6 : rect.bottom + 6,
        left: Math.max(8, Math.min(rect.left, window.innerWidth - popupW - 8)),
        above,
      });
    }, [popupH, popupW]);

    React.useEffect(() => {
      if (!open) return;
      updatePosition();
      const onDocMouseDown = (e: MouseEvent) => {
        const target = e.target as Node;
        if (!wrapRef.current?.contains(target) && !popoverRef.current?.contains(target)) {
          setOpen(false);
        }
      };
      const onDocKeyDown = (e: KeyboardEvent) => {
        if (e.key === 'Escape') setOpen(false);
      };
      document.addEventListener('mousedown', onDocMouseDown);
      document.addEventListener('keydown', onDocKeyDown);
      window.addEventListener('resize', updatePosition);
      window.addEventListener('scroll', updatePosition, true);
      return () => {
        document.removeEventListener('mousedown', onDocMouseDown);
        document.removeEventListener('keydown', onDocKeyDown);
        window.removeEventListener('resize', updatePosition);
        window.removeEventListener('scroll', updatePosition, true);
      };
    }, [open, updatePosition]);

    const openCalendar = () => {
      if (disabled || readOnly) return;
      const p = parseIsoParts(datePart) ?? parseIsoParts(todayIso)!;
      setView({ year: p.year, month: p.month });
      setOpen(true);
    };

    const emitValue = (next: string, { close = true }: { close?: boolean } = {}) => {
      const el = inputRef.current;
      if (el && el.value !== next) {
        const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
        setter?.call(el, next);
        el.dispatchEvent(new Event('input', { bubbles: true }));
      }
      if (!isControlled) setInternalValue(next);
      if (close) setOpen(false);
    };

    const emitDay = (dayIso: string) => {
      if (isDateTime) emitValue(`${dayIso}T${hour}:${minute}`, { close: false });
      else emitValue(dayIso, { close: true });
    };

    const emitTime = (nextHour: string, nextMinute: string) => {
      const baseDate = datePart || todayIso;
      emitValue(`${baseDate}T${nextHour}:${nextMinute}`, { close: false });
    };

    const emitTodayOrNow = () => {
      if (isDateTime) emitValue(`${todayIso}T${nowHour}:${nowMinute}`, { close: true });
      else emitValue(todayIso, { close: true });
    };

    const cells = React.useMemo(() => buildCalendarGrid(view), [view]);

    const prevMonthLast = toIso(view.year, view.month, 0);
    const nextMonthFirst = toIso(view.month === 11 ? view.year + 1 : view.year, (view.month + 1) % 12, 1);
    const canPrev = !minIso || prevMonthLast >= minIso;
    const canNext = !maxIso || nextMonthFirst <= maxIso;
    const todayDisabled = !!((minIso && todayIso < minIso) || (maxIso && todayIso > maxIso));

    const minYear = minIso ? Number(minIso.slice(0, 4)) : 9999;
    const maxYear = maxIso ? Number(maxIso.slice(0, 4)) : 0;
    const startYear = Math.min(1990, view.year - 5, minYear);
    const endYear = Math.max(2040, view.year + 5, maxYear);
    const years = React.useMemo(() => {
      const list: number[] = [];
      for (let y = startYear; y <= endYear; y++) list.push(y);
      return list;
    }, [startYear, endYear]);

    return (
      <div
        ref={wrapRef}
        className={cn(
          'relative inline-flex h-10 w-full items-center gap-0.5 rounded-lg border border-(--border-color) bg-(--bg-primary) pl-2.5 pr-1 text-sm text-(--text-primary) transition-[border-color,box-shadow] duration-150 hover:border-(--text-tertiary) focus-within:border-(--color-primary) focus-within:ring-2 focus-within:ring-(--color-primary)/20',
          disabled && 'cursor-not-allowed bg-(--bg-tertiary) opacity-60',
          className,
        )}
      >
        <input
          ref={mergeRef}
          type={mode}
          value={value}
          defaultValue={defaultValue}
          min={min}
          max={max}
          disabled={disabled}
          readOnly={readOnly}
          required={required}
          onChange={(e) => {
            if (!isControlled) setInternalValue(e.target.value);
            onChange?.(e);
          }}
          onClick={(e) => {
            onClick?.(e);
            openCalendar();
          }}
          onKeyDown={(e) => {
            onKeyDown?.(e);
            if (e.key === 'Escape') setOpen(false);
          }}
          className="w-full min-w-0 appearance-none border-0 bg-transparent p-0 text-sm tabular-nums text-inherit outline-none [&::-webkit-calendar-picker-indicator]:hidden [&::-webkit-inner-spin-button]:hidden"
          {...rest}
        />

        {liveValue !== '' && !disabled && !readOnly && !required && (
          <button
            type="button"
            tabIndex={-1}
            aria-label="Xóa ngày"
            onMouseDown={(e) => e.preventDefault()}
            onClick={(e) => {
              e.stopPropagation();
              emitValue('');
            }}
            className="grid h-5 w-5 shrink-0 place-items-center rounded-md text-(--text-tertiary) transition-colors hover:bg-(--bg-tertiary) hover:text-(--text-primary)"
          >
            <X className="h-3.5 w-3.5" aria-hidden />
          </button>
        )}

        <button
          type="button"
          tabIndex={-1}
          aria-label="Mở lịch"
          aria-haspopup="dialog"
          aria-expanded={open}
          disabled={disabled || readOnly}
          onMouseDown={(e) => e.preventDefault()}
          onClick={(e) => {
            e.stopPropagation();
            if (open) setOpen(false);
            else openCalendar();
          }}
          className={cn(
            'grid h-6 w-6 shrink-0 place-items-center rounded-md text-(--text-secondary) transition-colors hover:bg-(--bg-tertiary) hover:text-(--color-primary) disabled:pointer-events-none',
            open && 'bg-(--color-primary-light) text-(--color-primary)',
          )}
        >
          <Calendar className="h-4 w-4" aria-hidden />
        </button>

        {open &&
          !disabled &&
          createPortal(
            <div
              ref={popoverRef}
              role="dialog"
              aria-label={isDateTime ? 'Chọn ngày và giờ' : 'Chọn ngày'}
              onPointerDown={(e) => e.stopPropagation()}
              onMouseDown={(e) => e.stopPropagation()}
              onClick={(e) => e.stopPropagation()}
              style={{
                position: 'fixed',
                top: pos.top,
                left: pos.left,
                width: popupW,
                transform: pos.above ? 'translateY(-100%)' : undefined,
                pointerEvents: 'auto',
              }}
              className="pointer-events-auto z-[100] rounded-xl border border-(--border-color) bg-(--bg-primary) p-3 shadow-[0_12px_32px_-8px_rgba(15,23,42,0.16),0_4px_12px_-4px_rgba(15,23,42,0.08)] dark:shadow-[0_16px_36px_-8px_rgba(0,0,0,0.55)]"
            >
              <div className="mb-2 flex items-center justify-between gap-1">
                <button
                  type="button"
                  aria-label="Tháng trước"
                  disabled={!canPrev}
                  onClick={() => setView((v) => shiftMonth(v, -1))}
                  className="grid h-7 w-7 shrink-0 place-items-center rounded-lg text-(--text-secondary) transition-colors hover:bg-(--bg-tertiary) hover:text-(--text-primary) disabled:cursor-not-allowed disabled:opacity-30"
                >
                  <ChevronLeft className="h-4 w-4" aria-hidden />
                </button>

                <div className="flex items-center gap-1">
                  <select
                    aria-label="Chọn tháng"
                    value={view.month}
                    onChange={(e) => setView((v) => ({ ...v, month: Number(e.target.value) }))}
                    className="h-7 cursor-pointer rounded-md border border-transparent bg-transparent px-1.5 text-[13px] font-semibold text-(--text-primary) outline-none hover:bg-(--bg-tertiary) focus:border-(--color-primary)"
                  >
                    {MONTHS.map((label, idx) => (
                      <option key={label} value={idx}>
                        {label}
                      </option>
                    ))}
                  </select>
                  <select
                    aria-label="Chọn năm"
                    value={view.year}
                    onChange={(e) => setView((v) => ({ ...v, year: Number(e.target.value) }))}
                    className="h-7 cursor-pointer rounded-md border border-transparent bg-transparent px-1.5 text-[13px] font-semibold tabular-nums text-(--text-primary) outline-none hover:bg-(--bg-tertiary) focus:border-(--color-primary)"
                  >
                    {years.map((y) => (
                      <option key={y} value={y}>
                        {y}
                      </option>
                    ))}
                  </select>
                </div>

                <button
                  type="button"
                  aria-label="Tháng sau"
                  disabled={!canNext}
                  onClick={() => setView((v) => shiftMonth(v, 1))}
                  className="grid h-7 w-7 shrink-0 place-items-center rounded-lg text-(--text-secondary) transition-colors hover:bg-(--bg-tertiary) hover:text-(--text-primary) disabled:cursor-not-allowed disabled:opacity-30"
                >
                  <ChevronRight className="h-4 w-4" aria-hidden />
                </button>
              </div>

              <div className="mb-1 grid grid-cols-7 border-b border-(--border-subtle) pb-1.5">
                {DOW.map((d, i) => (
                  <div
                    key={d}
                    className={cn(
                      'text-center text-[11px] font-semibold tracking-wide',
                      i === 6 ? 'text-red-500' : 'text-(--text-tertiary)',
                    )}
                  >
                    {d}
                  </div>
                ))}
              </div>

              <div className="grid grid-cols-7 gap-y-0.5">
                {cells.map((c) => {
                  const isSelected = datePart === c.iso;
                  const isToday = todayIso === c.iso;
                  const outOfRange = !!((minIso && c.iso < minIso) || (maxIso && c.iso > maxIso));
                  return (
                    <button
                      key={c.iso}
                      type="button"
                      disabled={outOfRange}
                      aria-label={c.iso}
                      aria-pressed={isSelected}
                      onClick={() => !outOfRange && emitDay(c.iso)}
                      className={cn(
                        'mx-auto flex h-8 w-8 items-center justify-center rounded-lg text-[13px] font-medium tabular-nums transition-colors',
                        isSelected
                          ? 'bg-(--color-primary) font-semibold text-white shadow-xs hover:bg-(--color-primary-hover)'
                          : outOfRange
                            ? 'cursor-not-allowed text-(--text-tertiary) line-through opacity-30'
                            : cn(
                                'hover:bg-(--color-primary-light) hover:text-(--color-primary)',
                                !c.inMonth
                                  ? 'text-(--text-tertiary) opacity-55'
                                  : c.dow === 6
                                    ? 'text-red-500'
                                    : 'text-(--text-primary)',
                                isToday && 'font-semibold text-(--color-primary) ring-1 ring-inset ring-(--color-primary)/45',
                              ),
                      )}
                    >
                      {c.day}
                    </button>
                  );
                })}
              </div>

              {isDateTime && (
                <div className="mt-2.5 flex items-center justify-between gap-2 border-t border-(--border-subtle) pt-2.5">
                  <span className="text-xs font-medium text-(--text-secondary)">Giờ : Phút</span>
                  <div className="flex items-center gap-1">
                    <select
                      aria-label="Chọn giờ"
                      value={hour}
                      onChange={(e) => emitTime(e.target.value, minute)}
                      className="h-7 cursor-pointer rounded-md border border-(--border-color) bg-(--bg-primary) px-1.5 text-xs font-semibold tabular-nums text-(--text-primary) outline-none focus:border-(--color-primary)"
                    >
                      {HOURS.map((h) => (
                        <option key={h} value={h}>
                          {h}
                        </option>
                      ))}
                    </select>
                    <span className="text-xs font-semibold text-(--text-secondary)">:</span>
                    <select
                      aria-label="Chọn phút"
                      value={minute}
                      onChange={(e) => emitTime(hour, e.target.value)}
                      className="h-7 cursor-pointer rounded-md border border-(--border-color) bg-(--bg-primary) px-1.5 text-xs font-semibold tabular-nums text-(--text-primary) outline-none focus:border-(--color-primary)"
                    >
                      {MINUTES.map((m) => (
                        <option key={m} value={m}>
                          {m}
                        </option>
                      ))}
                    </select>
                  </div>
                </div>
              )}

              <div className="mt-2 flex items-center justify-between border-t border-(--border-subtle) pt-2">
                {!required ? (
                  <button
                    type="button"
                    onClick={() => emitValue('')}
                    className="rounded-md px-2 py-1 text-xs font-semibold text-(--text-secondary) transition-colors hover:bg-(--bg-tertiary) hover:text-(--text-primary)"
                  >
                    Xóa
                  </button>
                ) : (
                  <span />
                )}
                <div className="flex items-center gap-1">
                  <button
                    type="button"
                    disabled={todayDisabled}
                    onClick={() => !todayDisabled && emitTodayOrNow()}
                    className="rounded-md px-2 py-1 text-xs font-semibold text-(--color-primary) transition-colors hover:bg-(--color-primary-light) disabled:cursor-not-allowed disabled:opacity-40"
                  >
                    {isDateTime ? 'Bây giờ' : 'Hôm nay'}
                  </button>
                  {isDateTime && (
                    <button
                      type="button"
                      onClick={() => setOpen(false)}
                      className="rounded-md bg-(--color-primary) px-2.5 py-1 text-xs font-semibold text-white transition-colors hover:bg-(--color-primary-hover)"
                    >
                      Xong
                    </button>
                  )}
                </div>
              </div>
            </div>,
            document.body,
          )}
      </div>
    );
  },
);
