import { cleanup, screen, waitFor, within } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { apiClient } from '@/shared/api/axios';
import { installMockApi } from '@/shared/api/mock/mock-api';
import { shopApi } from '@/shared/api/shop.api';
import { useCartDrawer } from '@/shared/stores/cart-drawer.store';
import { CartDrawer } from './CartDrawer';
import { loginAs, renderRoutes } from './testing';

// UC61: ngăn giỏ bên phải. Giỏ khach@: Hạt Royal Canin × 1 + Pate Whiskas × 2 (486.000 đ); khachmoi@ giỏ rỗng.

beforeAll(() => installMockApi(apiClient));
beforeEach(async () => {
  useCartDrawer.setState({ open: true });
  await loginAs();
});
afterEach(() => vi.restoreAllMocks());

const renderDrawer = () => renderRoutes(<Route path="*" element={<CartDrawer />} />, '/shop');
const dialog = () => screen.findByRole('dialog', { name: /Giỏ hàng/ });

describe('CartDrawer (UC61)', () => {
  it('hiện các dòng hàng, tạm tính và hai nút đi tiếp', async () => {
    renderDrawer();
    const d = await dialog();
    expect(await within(d).findByText('Hạt Royal Canin Mini Adult 2kg')).toBeInTheDocument();
    expect(within(d).getByText('Tạm tính').nextSibling).toHaveTextContent('486.000 đ');
    expect(within(d).getByRole('link', { name: 'Thanh toán' })).toHaveAttribute('href', '/checkout');
    expect(within(d).getByRole('link', { name: 'Xem giỏ hàng' })).toHaveAttribute('href', '/cart');
  });

  it('tăng số lượng và xóa dòng ghi thẳng lên giỏ', async () => {
    const { user } = renderDrawer();
    const d = await dialog();
    await user.click(await within(d).findByRole('button', { name: 'Tăng số lượng Hạt Royal Canin Mini Adult 2kg' }));
    await waitFor(async () => expect((await shopApi.getCart()).items.find((i) => i.productId === 1)?.quantity).toBe(2));
    await user.click(await within(d).findByRole('button', { name: 'Xóa Hạt Royal Canin Mini Adult 2kg' }));
    await waitFor(() => expect(within(d).queryByText('Hạt Royal Canin Mini Adult 2kg')).not.toBeInTheDocument());
    expect((await shopApi.getCart()).items.some((i) => i.productId === 1)).toBe(false);
  });

  it('bấm Thanh toán: sang /checkout và ngăn tự đóng', async () => {
    const { user } = renderDrawer();
    await user.click(await within(await dialog()).findByRole('link', { name: 'Thanh toán' }));
    expect(screen.getByTestId('url')).toHaveTextContent('/checkout');
    await waitFor(() => expect(useCartDrawer.getState().open).toBe(false));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('có hàng hết: khóa Thanh toán và nhắc xóa khỏi giỏ', async () => {
    const cart = await shopApi.getCart();
    vi.spyOn(shopApi, 'getCart').mockResolvedValue({ ...cart, items: cart.items.map((i, n) => (n === 0 ? { ...i, available: false } : i)) });
    renderDrawer();
    const d = await dialog();
    expect(await within(d).findByRole('note')).toHaveTextContent('Có sản phẩm đã hết hàng');
    expect(within(d).getByRole('button', { name: 'Thanh toán' })).toBeDisabled();
    expect(within(d).queryByRole('link', { name: 'Thanh toán' })).not.toBeInTheDocument();
  });

  it('giỏ rỗng (khachmoi@): khung trống dẫn tới cửa hàng, không có nút thanh toán', async () => {
    await loginAs('khachmoi@petcare.vn');
    renderDrawer();
    const d = await dialog();
    expect(await within(d).findByText('Giỏ hàng trống')).toBeInTheDocument();
    expect(within(d).getByRole('link', { name: 'Khám phá cửa hàng' })).toHaveAttribute('href', '/shop');
    expect(within(d).queryByRole('link', { name: 'Thanh toán' })).not.toBeInTheDocument();
  });

  it('gỡ ngăn khi đang mở (đăng xuất, Back): cờ mở được đặt lại, lần gắn sau không tự bật', async () => {
    renderDrawer();
    await dialog();
    cleanup();
    expect(useCartDrawer.getState().open).toBe(false);
  });

  it('đóng bằng nút X (tên tiếng Việt)', async () => {
    const { user } = renderDrawer();
    await dialog();
    await user.click(screen.getByRole('button', { name: 'Đóng bảng bên' }));
    expect(useCartDrawer.getState().open).toBe(false);
  });
});
