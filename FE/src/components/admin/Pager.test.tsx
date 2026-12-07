import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { Pager, useClientPagination } from './Pager';

function ClientTable({ total }: { total: number }) {
  const items = Array.from({ length: total }, (_, i) => `item-${i + 1}`);
  const pager = useClientPagination(items);
  return (
    <div>
      <ul>{pager.rows.map((x) => <li key={x}>{x}</li>)}</ul>
      <Pager data={pager.pageData} unit="mục" size={pager.size} onPage={pager.onPage} onSizeChange={pager.onSizeChange} />
    </div>
  );
}

describe('Pager', () => {
  it('ẩn khi totalElements === 0', () => {
    const { container } = render(
      <Pager data={{ page: 0, totalPages: 0, totalElements: 0, size: 20 }} unit="dòng" onPage={vi.fn()} onSizeChange={vi.fn()} />,
    );
    expect(container).toBeEmptyDOMElement();
  });

  it('hiện bộ chọn size và ẩn nút chuyển trang khi chỉ có 1 trang', async () => {
    const onSize = vi.fn();
    const user = userEvent.setup();
    render(
      <Pager
        data={{ page: 0, totalPages: 1, totalElements: 7, size: 10 }}
        unit="đơn"
        onPage={vi.fn()}
        size={10}
        onSizeChange={onSize}
      />,
    );

    expect(screen.getByText('Trang 1/1 · 7 đơn')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Sau' })).not.toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText('Số dòng mỗi trang'), '50');
    expect(onSize).toHaveBeenCalledWith(50);
  });

  it('hiện số trang + dấu ba chấm khi nhiều trang và gọi đúng page 0-based', async () => {
    const onPage = vi.fn();
    const user = userEvent.setup();
    render(
      <Pager
        data={{ page: 4, totalPages: 19, totalElements: 190, size: 10 }}
        unit="dòng"
        onPage={onPage}
        size={10}
        onSizeChange={vi.fn()}
      />,
    );

    expect(screen.getByRole('button', { name: 'Trang 1' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Trang 5' })).toHaveAttribute('aria-current', 'page');
    expect(screen.getByRole('button', { name: 'Trang 19' })).toBeInTheDocument();
    expect(screen.getAllByText('…').length).toBeGreaterThanOrEqual(1);

    await user.click(screen.getByRole('button', { name: 'Trang 19' }));
    expect(onPage).toHaveBeenCalledWith(18);
  });

  it('render qua portal vào #ws-pager-slot khi pinned', () => {
    render(
      <div>
        <div id="content">
          <Pager data={{ page: 0, totalPages: 2, totalElements: 25, size: 20 }} unit="mục" onPage={vi.fn()} />
        </div>
        <div id="ws-pager-slot" data-testid="pager-slot" />
      </div>,
    );

    expect(screen.getByTestId('pager-slot')).toHaveTextContent('Trang 1/2 · 25 mục');
  });

  it('useClientPagination: mặc định 20/trang, đổi trang và đổi size, kẹp safePage khi danh sách co lại', async () => {
    const user = userEvent.setup();
    const { rerender } = render(<ClientTable total={35} />);

    expect(screen.getByText('Trang 1/2 · 35 mục')).toBeInTheDocument();
    expect(screen.getAllByRole('listitem')).toHaveLength(20);

    await user.click(screen.getByRole('button', { name: 'Sau' }));
    expect(screen.getByText('Trang 2/2 · 35 mục')).toBeInTheDocument();
    expect(screen.getAllByRole('listitem')).toHaveLength(15);

    rerender(<ClientTable total={12} />);
    expect(screen.getByText('Trang 1/1 · 12 mục')).toBeInTheDocument();
    expect(screen.getAllByRole('listitem')).toHaveLength(12);

    await user.selectOptions(screen.getByLabelText('Số dòng mỗi trang'), '10');
    expect(screen.getByText('Trang 1/2 · 12 mục')).toBeInTheDocument();
    expect(screen.getAllByRole('listitem')).toHaveLength(10);
  });
});

