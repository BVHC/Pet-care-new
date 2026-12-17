import { cn } from '@/lib/utils';

export function CountBadge({ count, className }: { count?: number; className?: string }) {
  if (!count || count <= 0) return null;
  return (
    <span
      aria-hidden
      className={cn(
        'inline-flex h-5 min-w-5 shrink-0 items-center justify-center rounded-full bg-(--ws-urgent-bg) px-1.5 text-[11px] font-bold leading-none text-(--ws-urgent-ink)',
        className,
      )}
    >
      {count > 99 ? '99+' : count}
    </span>
  );
}

