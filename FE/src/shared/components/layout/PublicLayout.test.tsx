import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { loginAs } from '@/components/customer/shop/testing';
import { apiClient } from '../../api/axios';
import { installMockApi } from '../../api/mock/mock-api';
import { shopApi } from '../../api/shop.api';
import { useCartDrawer } from '../../stores/cart-drawer.store';
import { useSession } from '../../stores/session.store';
import { PublicLayout } from './PublicLayout';

// Huy hiệu giỏ lấy từ GET /me/cart (shop-v1 #1): giỏ mẫu khach@ = 1 túi hạt + 2 gói pate = 3 sản phẩm. Khách vãng lai và nhân viên không có giỏ nên không được gọi API.

beforeAll(() => installMockApi(apiClient));
beforeEach(() => {
  useSession.getState().clear();
  useCartDrawer.setState({ open: false });
});
afterEach(() => vi.restoreAllMocks());

function renderLayout() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/']}>
        <Routes>
          <Route element={<PublicLayout />}>
            <Route path="/" element={<p>Nội dung trang</p>} />
            <Route path="/cart" element={<p>Trang giỏ hàng</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

/** Huy hiệu đỏ bên cạnh biểu tượng giỏ ở header (có thể có hai bản cho hai hàng của header). */
const badges = () => Array.from(document.querySelectorAll('span.bg-red-600')).map((el) => el.textContent);

describe('PublicLayout: huy hiệu giỏ hàng', () => {
  it('khách hàng: hiện tổng số lượng trong giỏ trên BE', async () => {
    await loginAs();
    renderLayout();
    await waitFor(() => expect(badges().length).toBeGreaterThan(0));
    expect(new Set(badges())).toEqual(new Set(['3']));
  });

  it('khách vãng lai: không có huy hiệu và không gọi API giỏ', async () => {
    const getCart = vi.spyOn(shopApi, 'getCart');
    renderLayout();
    expect(await screen.findByText('Nội dung trang')).toBeInTheDocument();
    expect(badges()).toEqual([]);
    expect(getCart).not.toHaveBeenCalled();
  });

  it('nhân viên (lễ tân): không có huy hiệu và không gọi API giỏ', async () => {
    await loginAs('reception@store1.vn');
    const getCart = vi.spyOn(shopApi, 'getCart');
    renderLayout();
    expect(await screen.findByText('Nội dung trang')).toBeInTheDocument();
    expect(badges()).toEqual([]);
    expect(getCart).not.toHaveBeenCalled();
  });

  it('giỏ rỗng (khachmoi@): không hiện số 0', async () => {
    await loginAs('khachmoi@petcare.vn');
    const getCart = vi.spyOn(shopApi, 'getCart');
    renderLayout();
    await waitFor(() => expect(getCart).toHaveBeenCalled());
    expect(await screen.findByText('Nội dung trang')).toBeInTheDocument();
    expect(badges()).toEqual([]);
  });
});

// Nút giỏ ở header (có hai bản cho hai hàng của header): khách hàng mở ngăn giỏ bên phải, người khác đi tới /cart như cũ.
const cartButton = () => document.querySelector('svg.lucide-shopping-cart')!.closest('div')!;

describe('PublicLayout: nút giỏ ở header', () => {
  it('khách hàng: mở ngăn giỏ bên phải, không rời trang', async () => {
    await loginAs();
    renderLayout();
    await waitFor(() => expect(badges().length).toBeGreaterThan(0));
    await userEvent.click(cartButton());
    expect(await screen.findByRole('dialog', { name: /Giỏ hàng/ })).toBeInTheDocument();
    expect(screen.getByText('Nội dung trang')).toBeInTheDocument();
  });

  it('khách vãng lai: đi tới trang /cart, không mở ngăn giỏ', async () => {
    renderLayout();
    await userEvent.click(cartButton());
    expect(await screen.findByText('Trang giỏ hàng')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
