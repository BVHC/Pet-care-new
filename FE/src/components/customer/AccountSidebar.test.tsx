import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { useSession } from '../../shared/stores/session.store';
import { AccountSidebar } from './AccountSidebar';

// Menu tài khoản của khách: mục "Lưu trú của tôi" (UC60) nằm ngay dưới "Lịch hẹn".

const renderSidebar = (active?: Parameters<typeof AccountSidebar>[0]['active']) =>
  render(
    <MemoryRouter>
      <AccountSidebar active={active} />
    </MemoryRouter>,
  );

describe('AccountSidebar: mục "Lưu trú của tôi"', () => {
  it('dẫn tới /boarding-bookings và nằm ngay dưới "Lịch hẹn"', () => {
    renderSidebar();
    const links = screen.getAllByRole('link');
    const hrefs = links.map((l) => l.getAttribute('href'));
    expect(screen.getByRole('link', { name: 'Lưu trú của tôi' })).toHaveAttribute('href', '/boarding-bookings');
    expect(hrefs.indexOf('/boarding-bookings')).toBe(hrefs.indexOf('/appointments') + 1);
    expect(screen.getByRole('link', { name: 'Lịch hẹn' })).toHaveAttribute('href', '/appointments');
  });

  it('active="boarding" chỉ tô sáng mục lưu trú, không tô mục lịch hẹn', () => {
    renderSidebar('boarding');
    const boarding = screen.getByRole('link', { name: 'Lưu trú của tôi' });
    const appointments = screen.getByRole('link', { name: 'Lịch hẹn' });
    expect(boarding.className).toMatch(/navItemActive/);
    expect(appointments.className).not.toMatch(/navItemActive/);
  });
});

// L-23: chữ viết tắt trên avatar lấy chữ đầu của họ và của tên cuối ("Nguyễn Văn An" → "NA"), như avatar bác sĩ; trước đây lấy chữ đầu của HAI TỪ CUỐI ("VA").
describe('AccountSidebar: chữ viết tắt trên avatar', () => {
  const avatarOf = (name: string) => {
    const { container, unmount } = render(
      <MemoryRouter>
        <AccountSidebar userName={name} />
      </MemoryRouter>,
    );
    const text = container.querySelector('[class*="userAvatar"]')?.textContent;
    unmount();
    return text;
  };

  it.each([
    ['Nguyễn Văn An', 'NA'],
    ['Nguyễn Thu Trang', 'NT'],
    ['Ánh', 'Á'],
    ['  Lê   Hoa ', 'LH'],
  ])('%s → %s', (name, expected) => {
    expect(avatarOf(name)).toBe(expected);
  });

  it('hiển thị ảnh đại diện khi có userAvatar hoặc từ session, lỗi tải thì quay về chữ viết tắt', () => {
    useSession.setState({
      account: { id: 1, email: 'an@petcare.vn', role: 'CUSTOMER', status: 'ACTIVE', isLocked: false, mustChangePassword: false },
      avatarUrl: 'https://cdn.example.com/session.jpg',
    });
    const { container, rerender } = render(
      <MemoryRouter>
        <AccountSidebar userName="Nguyễn Văn An" />
      </MemoryRouter>,
    );
    const img = container.querySelector('img[src="https://cdn.example.com/session.jpg"]');
    expect(img).not.toBeNull();
    fireEvent.error(img!);
    expect(container.querySelector('[class*="userAvatar"]')?.textContent).toBe('NA');

    rerender(
      <MemoryRouter>
        <AccountSidebar userName="Nguyễn Văn An" userAvatar="https://cdn.example.com/prop.jpg" />
      </MemoryRouter>,
    );
    expect(container.querySelector('img[src="https://cdn.example.com/prop.jpg"]')).not.toBeNull();
    useSession.getState().clear();
  });
});
