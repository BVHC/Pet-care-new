import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { customerPetApi } from '../../domains/pets/customer-pet.api';
import { ApiError } from '../../shared/api/api-error';
import { aiApi } from '../../shared/api/ai.api';
import { apiClient } from '../../shared/api/axios';
import { MOCK_PASSWORD } from '../../shared/api/mock/identity.mock';
import { installMockApi } from '../../shared/api/mock/mock-api';
import { useSession } from '../../shared/stores/session.store';
import { RecommendPage } from './RecommendPage';

// UC92. khach@petcare.vn có Mochi, Bim, Tôm; khachmoi@petcare.vn chưa có thú. Công thức điểm kiểm ở ai.mock.test.ts: ở đây chỉ kiểm cách hiện.

beforeAll(() => installMockApi(apiClient));
beforeEach(() => useSession.getState().clear());
const login = (email: string) => useSession.getState().login({ email, password: MOCK_PASSWORD });

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <RecommendPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return userEvent.setup();
}

describe('chưa đăng nhập hoặc không phải khách hàng', () => {
  it('khách vãng lai: lời mời đăng nhập, không gọi danh sách thú', async () => {
    const pets = vi.spyOn(customerPetApi, 'listMyPets');
    renderPage();
    expect(screen.getByRole('heading', { name: 'Gợi ý dành cho khách hàng của PetCare' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Đăng nhập' })).toHaveAttribute('href', '/auth/login');
    expect(pets).not.toHaveBeenCalled();
  });

  it('nhân viên (bác sĩ): nhắc dùng tài khoản khách, không gọi API của khách', async () => {
    await login('doctor@store1.vn');
    const pets = vi.spyOn(customerPetApi, 'listMyPets');
    renderPage();
    expect(screen.getByText(/Tài khoản nhân viên không có thú cưng/)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Đăng nhập' })).not.toBeInTheDocument();
    expect(pets).not.toHaveBeenCalled();
  });
});

describe('khách hàng', () => {
  it('khách chưa có thú: hướng dẫn thêm thú cưng, không gọi API gợi ý', async () => {
    await login('khachmoi@petcare.vn');
    const reco = vi.spyOn(aiApi, 'getRecommendations');
    renderPage();
    expect(await screen.findByRole('heading', { name: 'Bạn chưa có thú cưng nào' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Thêm thú cưng' })).toHaveAttribute('href', '/pets');
    expect(reco).not.toHaveBeenCalled();
  });

  it('thú của mình ở thanh bên; thú đầu tiên được chọn sẵn và hiện gợi ý theo nhóm kèm lý do, giá', async () => {
    await login('khach@petcare.vn');
    renderPage();
    const sidebar = await screen.findByRole('complementary', { name: 'Thú cưng của bạn' });
    for (const name of ['Mochi', 'Bim', 'Tôm']) expect(within(sidebar).getByRole('button', { name: new RegExp(name) })).toBeInTheDocument();
    expect(await screen.findByRole('heading', { level: 1, name: /^Gợi ý cho / })).toBeInTheDocument();
    // Ít nhất một nhóm có thẻ gợi ý với lý do, điểm phù hợp và giá
    const group = await screen.findByRole('region', { name: 'Sản phẩm' });
    const card = within(group).getAllByRole('listitem')[0];
    expect(card).toHaveTextContent(/Phù hợp \d+%/);
    expect(card).toHaveTextContent(/\d[\d.]* đ/);
  });

  it('đổi thú thì tải gợi ý của thú đó (mỗi thú một lần gọi #4)', async () => {
    await login('khach@petcare.vn');
    const reco = vi.spyOn(aiApi, 'getRecommendations');
    const user = renderPage();
    const sidebar = await screen.findByRole('complementary', { name: 'Thú cưng của bạn' });
    await screen.findByRole('region', { name: 'Sản phẩm' });
    const firstId = reco.mock.calls[0][0];
    const buttons = within(sidebar).getAllByRole('button');
    await user.click(buttons[1]);
    await waitFor(() => expect(reco.mock.calls.length).toBeGreaterThanOrEqual(2));
    expect(reco.mock.calls.at(-1)![0]).not.toBe(firstId);
    expect(buttons[1]).toHaveAttribute('aria-pressed', 'true');
  });

  it('lỗi từ BE (404): báo lỗi ngay trong khung, có Thử lại và gọi lại được', async () => {
    await login('khach@petcare.vn');
    vi.spyOn(aiApi, 'getRecommendations').mockRejectedValueOnce(new ApiError('RESOURCE_NOT_FOUND', 'Không tìm thấy thú cưng', 404));
    const user = renderPage();
    expect(await screen.findByRole('alert')).toHaveTextContent('Không tìm thấy thú cưng');
    await user.click(screen.getByRole('button', { name: 'Thử lại' }));
    expect(await screen.findByRole('region', { name: 'Sản phẩm' })).toBeInTheDocument();
  });

  it("thú chưa khai dị ứng: hiện 'Chưa có dị ứng nào được khai báo cho thú cưng này', không có chữ 'an toàn'", async () => {
    await login('khach@petcare.vn');
    renderPage();
    const note = await screen.findByRole('note');
    expect(note).toHaveTextContent('Chưa có dị ứng nào được khai báo cho thú cưng này');
    expect(note.textContent?.toLowerCase()).not.toContain('an toàn');
  });

  it('không còn mục nào vẫn hiện safetyNotes', async () => {
    await login('khach@petcare.vn');
    vi.spyOn(aiApi, 'getRecommendations').mockResolvedValueOnce({
      petId: 1,
      generatedAt: '2026-11-11T02:00:00Z',
      algorithmVersion: 'reco-v2.0',
      weights: { wA: 0.5, wH: 0.3, wP: 0.2, wC: null },
      items: [],
      reminders: [],
      safetyNotes: [
        {
          code: 'ALLERGEN_MATCH',
          count: 1,
          params: { allergens: 'Gà' },
          text: 'Đã ẩn 1 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà',
        },
      ],
    });
    renderPage();
    expect(await screen.findByRole('note')).toHaveTextContent('Đã ẩn 1 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà');
    expect(screen.getByRole('heading', { name: /Chưa có gợi ý phù hợp/ })).toBeInTheDocument();
  });

  it('S4: gửi SHOWN khi hiển thị, CTA PRODUCT gắn ngữ cảnh reco + gửi CLICKED, bấm Không phù hợp ẩn ngay', async () => {
    await login('khach@petcare.vn');
    const spy = vi.spyOn(aiApi, 'recordRecoEvents');
    const user = renderPage();
    const productRegion = await screen.findByRole('region', { name: 'Sản phẩm' });
    await waitFor(() =>
      expect(spy).toHaveBeenCalledWith(
        expect.objectContaining({
          events: expect.arrayContaining([expect.objectContaining({ eventType: 'SHOWN' })]),
        }),
      ),
    );
    const dismissButtons = within(productRegion).getAllByRole('button', { name: 'Không phù hợp' });
    const firstCard = dismissButtons[0].closest('li')!;
    const link = within(firstCard).getByRole('link', { name: /Xem sản phẩm/ });
    expect(link.getAttribute('href')).toMatch(/^\/shop\/\d+\?from=reco&petId=\d+&algo=reco-v2\.0$/);

    await user.click(link);
    await waitFor(() =>
      expect(spy).toHaveBeenCalledWith(
        expect.objectContaining({
          events: [expect.objectContaining({ eventType: 'CLICKED', group: 'PRODUCT', itemType: 'PRODUCT' })],
        }),
      ),
    );

    const countBefore = dismissButtons.length;
    await user.click(dismissButtons[0]);
    await waitFor(() =>
      expect(spy).toHaveBeenCalledWith(
        expect.objectContaining({
          events: [expect.objectContaining({ eventType: 'DISMISSED', group: 'PRODUCT', itemType: 'PRODUCT' })],
        }),
      ),
    );
    await waitFor(() => {
      const reg = screen.queryByRole('region', { name: 'Sản phẩm' });
      const nextCount = reg ? within(reg).getAllByRole('button', { name: 'Không phù hợp' }).length : 0;
      expect(nextCount).toBe(countBefore - 1);
    });
  });

  it('S2: hiện mục Nhắc chăm sóc khi có reminders, ngay cả khi items rỗng', async () => {
    await login('khach@petcare.vn');
    vi.spyOn(aiApi, 'getRecommendations').mockResolvedValueOnce({
      petId: 1,
      generatedAt: '2026-12-04T02:00:00Z',
      algorithmVersion: 'reco-v2.0',
      weights: { wA: 0.5, wH: 0.3, wP: 0.2, wC: null },
      items: [],
      safetyNotes: [],
      reminders: [
        {
          type: 'VACCINE_OVERDUE',
          urgency: 'HIGH',
          title: 'Lịch tiêm Dại đã quá hạn từ 01/12/2026',
          dueDate: '2026-12-01',
          actionPath: '/booking',
          actionLabel: 'Đặt lịch tiêm',
          params: { vaccineName: 'Dại', dueDate: '2026-12-01' },
        },
        {
          type: 'BIRTHDAY_SOON',
          urgency: 'LOW',
          title: 'Sắp đến sinh nhật lần thứ 3 vào ngày 10/12/2026',
          dueDate: '2026-12-10',
          actionPath: '/booking',
          actionLabel: 'Đặt lịch chăm sóc',
          params: { dueDate: '2026-12-10', ageYears: '3' },
        },
      ],
    });
    renderPage();
    const region = await screen.findByRole('region', { name: 'Nhắc chăm sóc' });
    expect(within(region).getByText('Lịch tiêm Dại đã quá hạn từ 01/12/2026')).toBeInTheDocument();
    expect(within(region).getByText('Sắp đến sinh nhật lần thứ 3 vào ngày 10/12/2026')).toBeInTheDocument();
    expect(within(region).getByRole('link', { name: /Đặt lịch tiêm/ })).toHaveAttribute('href', '/booking');
    expect(screen.getByRole('heading', { name: /Chưa có gợi ý phù hợp/ })).toBeInTheDocument();
  });
});
