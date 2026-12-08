import { useEffect, type RefObject } from 'react';

const MIN_COL_WIDTH = 64;

/**
 * Gắn tay nắm kéo thay đổi độ rộng cột cho mọi bảng `.table` nằm trong `containerRef`.
 * Double-click vào vạch phân cách để trả lại độ rộng mặc định của trình duyệt.
 */
export function useResizableTables(containerRef: RefObject<HTMLElement | null>) {
  useEffect(() => {
    const root = containerRef.current;
    if (!root) return;

    const attachHandles = () => {
      const headers = root.querySelectorAll<HTMLTableCellElement>('table.table > thead > tr > th');
      headers.forEach((th) => {
        if (th.querySelector(':scope > [data-col-resizer="true"]')) return;
        const handle = document.createElement('span');
        handle.className = 'table-col-resizer';
        handle.setAttribute('aria-hidden', 'true');
        handle.dataset.colResizer = 'true';
        th.appendChild(handle);
      });
    };

    attachHandles();

    let rafId = 0;
    const observer = new MutationObserver(() => {
      if (rafId) return;
      rafId = window.requestAnimationFrame(() => {
        rafId = 0;
        attachHandles();
      });
    });
    observer.observe(root, { childList: true, subtree: true });

    let cleanupDrag: (() => void) | null = null;

    const onMouseDown = (e: MouseEvent) => {
      const target = e.target as HTMLElement | null;
      const handle = target?.closest?.('[data-col-resizer="true"]') as HTMLElement | null;
      if (!handle) return;

      const th = handle.parentElement as HTMLTableCellElement | null;
      const table = th?.closest('table') as HTMLTableElement | null;
      const headRow = th?.parentElement;
      if (!th || !table || !headRow) return;

      e.preventDefault();
      e.stopPropagation();

      // Khóa chiều rộng hiện tại của từng cột trước khi chuyển sang table-layout: fixed.
      const ths = Array.from(headRow.querySelectorAll<HTMLTableCellElement>(':scope > th'));
      const widths = ths.map((cell) => cell.getBoundingClientRect().width);
      ths.forEach((cell, idx) => {
        if (widths[idx] > 0) cell.style.width = `${Math.round(widths[idx])}px`;
      });

      const startX = e.clientX;
      const startWidth = th.getBoundingClientRect().width;
      const startTableWidth = table.getBoundingClientRect().width;

      table.style.tableLayout = 'fixed';
      table.style.minWidth = '100%';
      table.style.width = `${Math.round(startTableWidth)}px`;
      table.dataset.resized = 'true';
      handle.dataset.resizing = 'true';

      const prevCursor = document.body.style.cursor;
      const prevSelect = document.body.style.userSelect;
      document.body.style.cursor = 'col-resize';
      document.body.style.userSelect = 'none';

      const onMove = (moveEvt: MouseEvent) => {
        const nextWidth = Math.max(MIN_COL_WIDTH, Math.round(startWidth + (moveEvt.clientX - startX)));
        th.style.width = `${nextWidth}px`;
        table.style.width = `${Math.max(startTableWidth + (nextWidth - startWidth), 0)}px`;
      };

      const onUp = () => {
        delete handle.dataset.resizing;
        document.body.style.cursor = prevCursor;
        document.body.style.userSelect = prevSelect;
        window.removeEventListener('mousemove', onMove);
        window.removeEventListener('mouseup', onUp);
        cleanupDrag = null;
      };

      cleanupDrag?.();
      cleanupDrag = onUp;
      window.addEventListener('mousemove', onMove);
      window.addEventListener('mouseup', onUp);
    };

    const onDblClick = (e: MouseEvent) => {
      const target = e.target as HTMLElement | null;
      const handle = target?.closest?.('[data-col-resizer="true"]') as HTMLElement | null;
      if (!handle) return;
      const table = handle.closest('table') as HTMLTableElement | null;
      if (!table) return;
      e.preventDefault();
      e.stopPropagation();
      table.querySelectorAll<HTMLTableCellElement>('thead > tr > th').forEach((cell) => {
        cell.style.width = '';
      });
      table.style.tableLayout = '';
      table.style.minWidth = '';
      table.style.width = '';
      delete table.dataset.resized;
    };

    root.addEventListener('mousedown', onMouseDown);
    root.addEventListener('dblclick', onDblClick);

    return () => {
      if (rafId) window.cancelAnimationFrame(rafId);
      observer.disconnect();
      root.removeEventListener('mousedown', onMouseDown);
      root.removeEventListener('dblclick', onDblClick);
      cleanupDrag?.();
    };
  }, [containerRef]);
}

