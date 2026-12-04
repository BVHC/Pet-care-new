import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { aiApi } from '@/shared/api/ai.api';
import { apiClient } from '@/shared/api/axios';
import { MOCK_PASSWORD } from '@/shared/api/mock/identity.mock';
import { installMockApi } from '@/shared/api/mock/mock-api';
import { useSession } from '@/shared/stores/session.store';
import { AddToCartButton } from './AddToCartButton';

beforeAll(() => installMockApi(apiClient));
beforeEach(async () => {
  useSession.getState().clear();
  await useSession.getState().login({ email: 'khach@petcare.vn', password: MOCK_PASSWORD });
});

function renderButton(initialEntry: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <AddToCartButton productId={1} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return userEvent.setup();
}

describe('AddToCartButton S4 reco telemetry', () => {
  it('gửi ADDED_TO_CART khi đến từ trang gợi ý (?from=reco&petId=...)', async () => {
    const spy = vi.spyOn(aiApi, 'recordRecoEvents');
    const user = renderButton('/shop/1?from=reco&petId=2&algo=reco-v2.0');
    await user.click(screen.getByRole('button', { name: 'Thêm vào giỏ' }));
    await waitFor(() =>
      expect(spy).toHaveBeenCalledWith({
        petId: 2,
        algorithmVersion: 'reco-v2.0',
        events: [{ eventType: 'ADDED_TO_CART', group: 'PRODUCT', itemType: 'PRODUCT', itemId: 1 }],
      }),
    );
  });

  it('không gửi ADDED_TO_CART khi mở sản phẩm bình thường ngoài gợi ý', async () => {
    const spy = vi.spyOn(aiApi, 'recordRecoEvents');
    spy.mockClear();
    const user = renderButton('/shop/1');
    await user.click(screen.getByRole('button', { name: 'Thêm vào giỏ' }));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Thêm vào giỏ' })).not.toBeDisabled());
    expect(spy).not.toHaveBeenCalled();
  });
});
