import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { customerPetApi } from '../../domains/pets/customer-pet.api';
import { apiClient } from '../../shared/api/axios';
import { MOCK_PASSWORD } from '../../shared/api/mock/identity.mock';
import { installMockApi } from '../../shared/api/mock/mock-api';
import { useSession } from '../../shared/stores/session.store';
import { isUploadConfigured, uploadImage } from '../../shared/utils/cloudinary';
import PetsPage from './PetsPage';

vi.mock('../../shared/utils/cloudinary', () => ({ isUploadConfigured: vi.fn(), uploadImage: vi.fn() }));

// khach@petcare.vn: Mochi (có bệnh án, hẹn tái khám 24/10/2026), Bim (có mũi tiêm), Tôm.

beforeAll(() => installMockApi(apiClient));
beforeEach(async () => {
  vi.mocked(isUploadConfigured).mockReturnValue(true);
  vi.mocked(uploadImage).mockReset();
  useSession.getState().clear();
  await useSession.getState().login({ email: 'khach@petcare.vn', password: MOCK_PASSWORD });
});
afterEach(() => vi.restoreAllMocks());

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/pets']}>
        <PetsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return userEvent.setup();
}

describe('PetsPage (UC24, UC25)', () => {
  it('liệt kê thú của tôi', async () => {
    renderPage();
    const list = await screen.findByRole('list', { name: 'Thú cưng của tôi' });
    for (const name of ['Mochi', 'Bim', 'Tôm']) expect(within(list).getByText(name)).toBeInTheDocument();
  });

  it('hồ sơ sức khỏe hiện chẩn đoán, đơn thuốc, lịch tái khám nhưng không có ghi chú nội bộ (BR-KH-07)', async () => {
    const user = renderPage();
    await user.click(await screen.findByText('Mochi'));
    const drawer = await screen.findByRole('dialog', { name: /Mochi/ });
    await user.click(within(drawer).getByRole('tab', { name: 'Sức khỏe' }));
    expect(await within(drawer).findByText('Viêm da dị ứng — tái khám')).toBeInTheDocument();
    expect(within(drawer).getByText('Tái khám ngày 24/10/2026')).toBeInTheDocument();
    expect(within(drawer).getAllByText(/Cetirizine 10mg/).length).toBeGreaterThan(0);
    expect(within(drawer).queryByText(/Chủ hay quên/)).not.toBeInTheDocument();
    expect(within(drawer).queryByText(/Cân nhắc đổi thức ăn/)).not.toBeInTheDocument();
  });

  it('chủ tự khai cân nặng: ≤ 0 bị chặn ở giao diện (BR-KH-04), giá trị hợp lệ thành lần đo mới nhất', async () => {
    const user = renderPage();
    await user.click(await screen.findByText('Bim'));
    const drawer = await screen.findByRole('dialog', { name: /Bim/ });
    await user.click(within(drawer).getByRole('tab', { name: 'Sức khỏe' }));
    const input = await within(drawer).findByLabelText('Cân nặng (kg)');
    await user.type(input, '0');
    await user.click(within(drawer).getByRole('button', { name: 'Ghi' }));
    expect(within(drawer).getByText('Cân nặng phải lớn hơn 0')).toBeInTheDocument();
    await user.clear(input);
    await user.type(input, '7,2');
    await user.click(within(drawer).getByRole('button', { name: 'Ghi' }));
    expect(await within(drawer).findByText('7.2 kg')).toBeInTheDocument();
  });

  it('chủ chỉ đổi dị ứng: gửi PUT /allergies, không gửi PATCH; ngăn kéo hiện \'Gà\'', async () => {
    const patch = vi.spyOn(apiClient, 'patch');
    const user = renderPage();
    await user.click(await screen.findByText('Mochi'));
    const drawer = await screen.findByRole('dialog', { name: /Mochi/ });
    await user.click(within(drawer).getByRole('button', { name: /Sửa thông tin/ }));
    const dialog = await screen.findByRole('dialog', { name: 'Sửa thông tin Mochi' });
    const chicken = await within(dialog).findByRole('button', { name: 'Gà' });
    await user.click(chicken);
    await user.click(within(dialog).getByRole('button', { name: 'Lưu thay đổi' }));
    expect(await within(drawer).findByText('Gà')).toBeInTheDocument();
    expect(patch).not.toHaveBeenCalled();
  });

  it('GET dị ứng chưa về: picker và nút lưu bị khóa, không gửi PUT', async () => {
    const put = vi.spyOn(apiClient, 'put');
    vi.spyOn(customerPetApi, 'listAllergies').mockImplementation(() => new Promise(() => {}));
    const user = renderPage();
    await user.click(await screen.findByText('Mochi'));
    const drawer = await screen.findByRole('dialog', { name: /Mochi/ });
    await user.click(within(drawer).getByRole('button', { name: /Sửa thông tin/ }));
    const dialog = await screen.findByRole('dialog', { name: 'Sửa thông tin Mochi' });
    expect(await within(dialog).findByRole('button', { name: 'Gà' })).toBeDisabled();
    expect(within(dialog).getByRole('button', { name: 'Lưu thay đổi' })).toBeDisabled();
    expect(put).not.toHaveBeenCalled();
  });

  it('tải ảnh thú cưng lên điền vào ô Ảnh thú cưng', async () => {
    vi.mocked(uploadImage).mockResolvedValueOnce('https://res.cloudinary.com/demo/image/upload/v1/petcare/pet.jpg');
    const user = renderPage();
    await user.click(await screen.findByText('Mochi'));
    const drawer = await screen.findByRole('dialog', { name: /Mochi/ });
    await user.click(within(drawer).getByRole('button', { name: /Sửa thông tin/ }));
    const dialog = await screen.findByRole('dialog', { name: 'Sửa thông tin Mochi' });
    await user.upload(within(dialog).getByLabelText('Tải ảnh lên (chọn tệp)'), new File(['p'], 'pet.png', { type: 'image/png' }));
    await waitFor(() =>
      expect(within(dialog).getByLabelText('Ảnh thú cưng')).toHaveValue('https://res.cloudinary.com/demo/image/upload/v1/petcare/pet.jpg'),
    );
  });
});
