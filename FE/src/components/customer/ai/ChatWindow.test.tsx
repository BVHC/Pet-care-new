import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ChatWindow } from './ChatWindow';
import type { useChat } from './useChat';

// Đổi cỡ khung chat: khung neo góc dưới phải nên kéo góc trên trái. jsdom không có layout nên ép getBoundingClientRect = 400 × 520 (cỡ mặc định);
// cửa sổ jsdom là 1024 × 768 nên trần là 992 × 640.

const chat = { entries: [], pending: false, send: vi.fn(), reset: vi.fn(), choosePet: vi.fn() } as unknown as ReturnType<typeof useChat>;

beforeEach(() => {
  // Như DOM thật: đọc cỡ đang áp bằng style, chưa áp thì là cỡ mặc định.
  vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
    const width = parseFloat(this.style.width) || 400;
    const height = parseFloat(this.style.height) || 520;
    return { width, height, x: 0, y: 0, top: 0, left: 0, right: width, bottom: height, toJSON: () => ({}) };
  });
});
afterEach(() => vi.restoreAllMocks());

const setup = () => {
  render(<ChatWindow chat={chat} onClose={() => {}} />);
  return { user: userEvent.setup(), box: screen.getByRole('region', { name: 'Trò chuyện với trợ lý AI' }), handle: screen.getByRole('button', { name: 'Đổi kích thước khung chat' }) };
};

describe('ChatWindow: đổi kích thước', () => {
  it('chưa chỉnh thì không ghi cỡ riêng (dùng cỡ mặc định của CSS)', () => {
    const { box } = setup();
    expect(box.style.width).toBe('');
    expect(box.style.height).toBe('');
  });

  it('kéo góc trên trái ra ngoài thì khung to thêm đúng quãng kéo', async () => {
    const { user, box, handle } = setup();
    await user.pointer([{ keys: '[MouseLeft>]', target: handle, coords: { clientX: 500, clientY: 500 } }, { coords: { clientX: 400, clientY: 450 } }, { keys: '[/MouseLeft]' }]);
    expect(box.style.width).toBe('500px');
    expect(box.style.height).toBe('570px');
  });

  it('thả chuột rồi thì di chuột tiếp không đổi cỡ nữa', async () => {
    const { user, box, handle } = setup();
    await user.pointer([{ keys: '[MouseLeft>]', target: handle, coords: { clientX: 500, clientY: 500 } }, { coords: { clientX: 450, clientY: 500 } }, { keys: '[/MouseLeft]' }]);
    await user.pointer({ coords: { clientX: 100, clientY: 100 } });
    expect(box.style.width).toBe('450px');
  });

  it('có chặn nhỏ nhất (320 × 360) và lớn nhất (theo cửa sổ)', async () => {
    const { user, box, handle } = setup();
    await user.pointer([{ keys: '[MouseLeft>]', target: handle, coords: { clientX: 0, clientY: 0 } }, { coords: { clientX: 900, clientY: 900 } }]);
    expect([box.style.width, box.style.height]).toEqual(['320px', '360px']);
    await user.pointer([{ coords: { clientX: -2000, clientY: -2000 } }, { keys: '[/MouseLeft]' }]);
    expect([box.style.width, box.style.height]).toEqual(['992px', '640px']);
  });

  it('bàn phím: mũi tên trái / lên phóng to, phải / xuống thu nhỏ, mỗi lần 24 px', async () => {
    const { user, box, handle } = setup();
    handle.focus();
    await user.keyboard('{ArrowLeft}{ArrowUp}');
    expect([box.style.width, box.style.height]).toEqual(['424px', '544px']);
    await user.keyboard('{ArrowRight}');
    expect(box.style.width).toBe('400px');
  });

  it('bấm đúp vào góc: về cỡ mặc định', async () => {
    const { user, box, handle } = setup();
    handle.focus();
    await user.keyboard('{ArrowLeft}');
    expect(box.style.width).toBe('424px');
    await user.dblClick(handle);
    expect(box.style.width).toBe('');
  });
});
