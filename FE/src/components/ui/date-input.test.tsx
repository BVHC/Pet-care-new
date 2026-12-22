import { useState } from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Dialog, DialogContent, DialogTitle } from './dialog';
import { Input } from './input';

afterEach(() => {
  vi.useRealTimers();
});

function Controlled({ initial = '', min, max, required, onChangeSpy }: {
  initial?: string;
  min?: string;
  max?: string;
  required?: boolean;
  onChangeSpy: (v: string) => void;
}) {
  const [val, setVal] = useState(initial);
  return (
    <label>
      Ngày tạo
      <Input
        type="date"
        value={val}
        min={min}
        max={max}
        required={required}
        onChange={(e) => {
          setVal(e.target.value);
          onChangeSpy(e.target.value);
        }}
      />
    </label>
  );
}

describe('DateInput (<Input type="date" />)', () => {
  it('mở lịch từ nút lịch, chọn ngày gọi onChange đúng 1 lần và đóng popover', async () => {
    const spy = vi.fn();
    const user = userEvent.setup();
    render(<Controlled initial="2026-12-07" onChangeSpy={spy} />);

    await user.click(screen.getByRole('button', { name: 'Mở lịch' }));
    expect(screen.getByRole('dialog', { name: 'Chọn ngày' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: '2026-12-15' }));
    expect(spy).toHaveBeenCalledTimes(1);
    expect(spy).toHaveBeenCalledWith('2026-12-15');
    expect(screen.queryByRole('dialog', { name: 'Chọn ngày' })).not.toBeInTheDocument();
    expect(screen.getByLabelText('Ngày tạo')).toHaveValue('2026-12-15');
  });

  it('nút Hôm nay chọn ngày hiện tại VN; nút Xóa ngày xóa sạch giá trị', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.setSystemTime(new Date('2026-12-07T09:00:00+07:00'));

    const spy = vi.fn();
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    render(<Controlled onChangeSpy={spy} />);

    await user.click(screen.getByRole('button', { name: 'Mở lịch' }));
    await user.click(screen.getByRole('button', { name: 'Hôm nay' }));
    expect(spy).toHaveBeenLastCalledWith('2026-12-07');

    await user.click(screen.getByRole('button', { name: 'Xóa ngày' }));
    expect(spy).toHaveBeenLastCalledWith('');
    expect(spy).toHaveBeenCalledTimes(2);
    expect(screen.getByLabelText('Ngày tạo')).toHaveValue('');
  });

  it('vô hiệu hóa ngày ngoài khoảng min/max và vẫn hỗ trợ fireEvent.change như input chuẩn', async () => {
    const spy = vi.fn();
    const user = userEvent.setup();
    render(<Controlled initial="2026-12-07" min="2026-12-05" max="2026-12-10" required onChangeSpy={spy} />);

    await user.click(screen.getByRole('button', { name: 'Mở lịch' }));
    expect(screen.getByRole('button', { name: '2026-12-04' })).toBeDisabled();
    expect(screen.getByRole('button', { name: '2026-12-11' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Xóa' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Xóa ngày' })).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Ngày tạo'), { target: { value: '2026-12-08' } });
    expect(spy).toHaveBeenCalledTimes(1);
    expect(spy).toHaveBeenCalledWith('2026-12-08');
  });

  it('hỗ trợ type="datetime-local": chọn ngày + giờ/phút, Bây giờ và Xong', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.setSystemTime(new Date('2026-12-07T09:15:00+07:00'));

    const spy = vi.fn();
    function DateTimeControlled() {
      const [val, setVal] = useState('2026-12-07T08:00');
      return (
        <label>
          Từ
          <Input
            type="datetime-local"
            value={val}
            onChange={(e) => {
              setVal(e.target.value);
              spy(e.target.value);
            }}
          />
        </label>
      );
    }

    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    render(<DateTimeControlled />);

    await user.click(screen.getByRole('button', { name: 'Mở lịch' }));
    expect(screen.getByRole('dialog', { name: 'Chọn ngày và giờ' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: '2026-12-10' }));
    expect(spy).toHaveBeenLastCalledWith('2026-12-10T08:00');
    expect(screen.getByRole('dialog', { name: 'Chọn ngày và giờ' })).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Chọn giờ'), '14');
    await user.selectOptions(screen.getByLabelText('Chọn phút'), '30');
    expect(spy).toHaveBeenLastCalledWith('2026-12-10T14:30');

    await user.click(screen.getByRole('button', { name: 'Xong' }));
    expect(screen.queryByRole('dialog', { name: 'Chọn ngày và giờ' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Mở lịch' }));
    await user.click(screen.getByRole('button', { name: 'Bây giờ' }));
    expect(spy).toHaveBeenLastCalledWith('2026-12-07T09:15');
  });

  it('hoạt động bên trong Radix Dialog: không bị khóa pointer-events và không đóng Dialog khi chọn ngày', async () => {
    const spy = vi.fn();
    const onOpenChange = vi.fn();
    const user = userEvent.setup();
    render(
      <Dialog open onOpenChange={onOpenChange}>
        <DialogContent>
          <DialogTitle>Sửa thông tin</DialogTitle>
          <Controlled initial="2026-12-07" onChangeSpy={spy} />
        </DialogContent>
      </Dialog>,
    );

    await user.click(screen.getByRole('button', { name: 'Mở lịch' }));
    const calendar = screen.getByRole('dialog', { name: 'Chọn ngày' });
    expect(calendar).toBeInTheDocument();
    expect(document.body.style.pointerEvents).toBe('none');
    expect(getComputedStyle(calendar).pointerEvents).toBe('auto');

    await user.selectOptions(screen.getByLabelText('Chọn tháng'), '10');
    await user.click(screen.getByRole('button', { name: '2026-11-15' }));
    expect(spy).toHaveBeenCalledWith('2026-11-15');
    expect(onOpenChange).not.toHaveBeenCalled();
  });
});
