import { screen } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { loginAs, renderRoutes } from '@/components/customer/shop/testing';
import { apiClient } from '@/shared/api/axios';
import { installMockApi } from '@/shared/api/mock/mock-api';
import { paymentApi } from '@/shared/api/payment.api';
import { shopApi } from '@/shared/api/shop.api';
import { VietQrPaymentPage } from './VietQrPaymentPage';

beforeAll(() => installMockApi(apiClient));
beforeEach(async () => {
  sessionStorage.clear();
  await loginAs();
});
afterEach(() => vi.restoreAllMocks());

function renderVietQr(query: string) {
  return renderRoutes(
    <>
      <Route path="/payment/vietqr" element={<VietQrPaymentPage />} />
      <Route path="/payment" element={<p>Trang kết quả thanh toán</p>} />
      <Route path="/order/:id" element={<p>Chi tiết đơn</p>} />
    </>,
    `/payment/vietqr${query}`,
  );
}

describe('VietQrPaymentPage (ADR-0175)', () => {
  it('hiển thị ảnh QR, thông tin ngân hàng và nội dung chuyển khoản; kiểm tra lại chuyển sang /payment khi đã PAID', async () => {
    const order = await shopApi.placeOrder({ branchId: 1, addressId: 1, paymentMethod: 'VIETQR' });
    const session = await paymentApi.pay(order.onlineOrderId);
    const { user } = renderVietQr(`?transactionId=${session.transactionId}`);

    expect(await screen.findByText('MB Bank · PET CARE')).toBeInTheDocument();
    expect(screen.getByText('0123456789')).toBeInTheDocument();
    expect(screen.getByText(session.code, { selector: 'p' })).toBeInTheDocument();
    const img = screen.getByRole('img', { name: `Mã VietQR cho giao dịch ${session.code}` });
    expect(img).toHaveAttribute('src', expect.stringContaining(`addInfo=${session.code}`));

    // Lễ tân duyệt dự phòng hoặc webhook ghi PAID -> trang chuyển sang /payment
    await loginAs('reception@store1.vn');
    await shopApi.confirmTransfer(order.onlineOrderId);
    await loginAs('khach@petcare.vn');

    await user.click(screen.getByRole('button', { name: 'Kiểm tra ngay' }));
    expect(await screen.findByText('Trang kết quả thanh toán')).toBeInTheDocument();
  });
});

