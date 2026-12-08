import { screen, waitFor, within } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { loginAs, renderRoutes } from '@/components/customer/shop/testing';
import { ApiError } from '@/shared/api/api-error';
import { apiClient, paymentGatewayClosed } from '@/shared/api/axios';
import { installMockApi } from '@/shared/api/mock/mock-api';
import { paymentApi } from '@/shared/api/payment.api';
import { profileApi } from '@/shared/api/profile.api';
import { shopApi } from '@/shared/api/shop.api';
import { CheckoutPage } from './CheckoutPage';

// UC62, shop-v1 #5–7: khach@ có giỏ 486.000 đ, sổ địa chỉ 2 dòng (Nguyễn Thu Trang là mặc định), chi nhánh xử lý duy nhất PetCare Cầu Giấy.
// Phí vận chuyển mặc định 30.000 đ, miễn phí từ 500.000 đ. Đặt xong sang cổng giả lập `/payment/mock-gateway?code=&amount=`.

// Vitest luôn chạy VITE_API_MOCK=true (toàn mock: cổng giả lập mở). Ca "chế độ hỗn hợp" thay hàm điều kiện bằng vi.mock; ba chế độ được kiểm thật ở
// `paymentClosedForRealOrders` (mock-scope.test.ts) và dòng VITE_API_MOCK_ONLY đã commit trong .env.example.
vi.mock('@/shared/api/axios', async (importOriginal) => ({ ...(await importOriginal<typeof import('@/shared/api/axios')>()), paymentGatewayClosed: vi.fn(() => false) }));

beforeAll(() => installMockApi(apiClient));
beforeEach(async () => {
  sessionStorage.clear();
  vi.mocked(paymentGatewayClosed).mockReturnValue(false);
  await loginAs();
});
afterEach(() => vi.restoreAllMocks());

function renderCheckout() {
  return renderRoutes(
    <>
      <Route path="/checkout" element={<CheckoutPage />} />
      <Route path="/payment/mock-gateway" element={<p>Cổng thanh toán giả lập</p>} />
      <Route path="/order/:id" element={<p>Chi tiết đơn</p>} />
    </>,
    '/checkout',
  );
}
const summary = () => screen.getByRole('complementary', { name: 'Tóm tắt đơn hàng' });
const placeBtn = () => screen.getByRole('button', { name: 'Đặt hàng và thanh toán' });
const quoted = () => waitFor(() => expect(placeBtn()).toBeEnabled());

describe('CheckoutPage (UC62)', () => {
  it('hiện địa chỉ trong sổ (mặc định chọn sẵn), chi nhánh xử lý và báo giá có phí vận chuyển', async () => {
    renderCheckout();
    const trang = await screen.findByRole('radio', { name: /Nguyễn Thu Trang/ });
    expect(trang).toBeChecked();
    expect(screen.getByRole('radio', { name: /Nguyễn Văn Bình/ })).not.toBeChecked();
    expect(await screen.findByRole('radio', { name: /PetCare Cầu Giấy/ })).toBeChecked();
    await quoted();
    expect(summary()).toHaveTextContent('Hạt Royal Canin Mini Adult 2kg');
    expect(within(summary()).getByLabelText('Số lượng Hạt Royal Canin Mini Adult 2kg')).toHaveTextContent('1');
    expect(summary()).toHaveTextContent('Tạm tính486.000 đ');
    expect(summary()).toHaveTextContent('Phí vận chuyển30.000 đ');
    expect(summary()).toHaveTextContent('Tổng cộng516.000 đ');
    expect(document.body).not.toHaveTextContent(/voucher|khuyến mãi/i);
  });

  it('phương thức thanh toán: VNPay chọn sẵn, COD chọn được, ví MoMo / ZaloPay mờ "Sắp có"', async () => {
    renderCheckout();
    expect(await screen.findByRole('radio', { name: /VNPay/ })).toBeChecked();
    expect(screen.getByRole('radio', { name: /COD/ })).toBeEnabled();
    expect(screen.getByRole('radio', { name: /MoMo/ })).toBeDisabled();
    expect(screen.getByRole('radio', { name: /ZaloPay/ })).toBeDisabled();
    expect(screen.getAllByText('Sắp có')).toHaveLength(2);
    expect(screen.getByText('Thẻ ATM nội địa')).toBeInTheDocument();
    // Ảnh thương hiệu nằm trong public/imgs/payment (COD không có logo nên dùng biểu tượng).
    expect(document.querySelector('img[src="/imgs/payment/momo.png"]')).toBeInTheDocument();
    expect(document.querySelector('img[src="/imgs/payment/vnpay.svg"]')).toBeInTheDocument();
    expect(document.querySelector('img[src="/imgs/payment/zalopay.svg"]')).toBeInTheDocument();
  });

  it('chọn COD: hiện ghi chú thanh toán tiền mặt, đặt đơn ở PROCESSING và không mở cổng thanh toán', async () => {
    const pay = vi.spyOn(paymentApi, 'pay');
    const place = vi.spyOn(shopApi, 'placeOrder');
    const { user } = renderCheckout();
    await quoted();
    await user.click(screen.getByRole('radio', { name: /COD/ }));
    expect(screen.getByRole('note')).toHaveTextContent('thanh toán tiền mặt cho người giao hàng');
    const codBtn = screen.getByRole('button', { name: 'Đặt hàng (COD)' });
    expect(codBtn).toBeEnabled();
    await user.click(codBtn);
    expect(place.mock.calls[0][0]).toEqual({ branchId: 1, addressId: 1, paymentMethod: 'COD' });
    expect(pay).not.toHaveBeenCalled();
    expect(await screen.findByText('Chi tiết đơn')).toBeInTheDocument();
    expect(screen.getByTestId('url')).toHaveTextContent(/^\/order\/\d+$/);
    expect((await shopApi.getCart()).items).toEqual([]);
    const newest = (await shopApi.listMyOrders({ size: 1 })).content[0];
    expect(newest).toMatchObject({ status: 'PROCESSING', paymentMethod: 'COD', total: 516_000 });
  });

  it('tiền hàng đạt ngưỡng: báo giá ghi miễn phí vận chuyển', async () => {
    await shopApi.setCartItem(1, { quantity: 2 });
    renderCheckout();
    await quoted();
    expect(summary()).toHaveTextContent('Phí vận chuyểnMiễn phí');
    expect(summary()).toHaveTextContent('Tổng cộng936.000 đ');
  });

  it('chọn địa chỉ khác vẫn báo giá lại được', async () => {
    const quote = vi.spyOn(shopApi, 'quote');
    const { user } = renderCheckout();
    await user.click(await screen.findByRole('radio', { name: /Nguyễn Văn Bình/ }));
    await waitFor(() => expect(quote).toHaveBeenLastCalledWith({ branchId: 1, addressId: 2 }));
    await quoted();
  });

  it('đặt hàng: tạo đơn PENDING_PAYMENT, dọn giỏ rồi chuyển sang cổng giả lập', async () => {
    const { user } = renderCheckout();
    await quoted();
    await user.click(placeBtn());
    expect(await screen.findByText('Cổng thanh toán giả lập')).toBeInTheDocument();
    expect(screen.getByTestId('url')).toHaveTextContent(/^\/payment\/mock-gateway\?code=TT-.+&amount=516000$/);
    expect((await shopApi.getCart()).items).toEqual([]);
    const newest = (await shopApi.listMyOrders({ size: 1 })).content[0];
    expect(newest).toMatchObject({ status: 'PENDING_PAYMENT', total: 516_000, itemCount: 2 });
  });

  it('giỏ vừa bị xóa ở nơi khác (400 BR-BH-08): lỗi hiện ngay, không tạo đơn', async () => {
    const { user } = renderCheckout();
    await quoted();
    await shopApi.clearCart();
    const before = (await shopApi.listMyOrders()).totalElements;
    await user.click(placeBtn());
    expect(await screen.findByRole('alert')).toHaveTextContent('Giỏ hàng trống hoặc không còn sản phẩm bán được');
    expect((await shopApi.listMyOrders()).totalElements).toBe(before);
    expect(screen.getByTestId('url')).toHaveTextContent('/checkout');
  });

  it('hết hàng giữa chừng (400 BR-BH-08 của BE): lỗi hiện ngay chỗ bấm, giữ nguyên màn đặt hàng, nút đặt dùng lại được', async () => {
    vi.spyOn(shopApi, 'placeOrder').mockRejectedValueOnce(new ApiError('BUSINESS_RULE_VIOLATION', 'Chi nhánh không đủ hàng cho Pate Whiskas 85g (cần 4, còn 3) (BR-BH-08)', 400));
    const { user } = renderCheckout();
    await quoted();
    await user.click(placeBtn());
    expect(await screen.findByRole('alert')).toHaveTextContent('Chi nhánh không đủ hàng cho Pate Whiskas 85g (cần 4, còn 3)');
    // Lỗi nằm cùng khung với nút đặt, không ở đầu trang.
    expect(screen.getByRole('alert').closest('aside')).toContainElement(placeBtn());
    expect(screen.getByTestId('url')).toHaveTextContent('/checkout');
    await quoted();
  });

  it('địa chỉ không còn trong sổ (404 của BE, cả địa chỉ của khách khác): báo "địa chỉ giao hàng không hợp lệ", không tạo đơn', async () => {
    vi.spyOn(shopApi, 'placeOrder').mockRejectedValueOnce(new ApiError('RESOURCE_NOT_FOUND', 'Không tìm thấy địa chỉ giao hàng #1', 404));
    const { user } = renderCheckout();
    await quoted();
    await user.click(placeBtn());
    expect(await screen.findByRole('alert')).toHaveTextContent('Địa chỉ giao hàng không hợp lệ');
    expect(screen.getByTestId('url')).toHaveTextContent('/checkout');
    await quoted();
  });

  it('báo giá lỗi 404 địa chỉ: cùng thông báo "địa chỉ giao hàng không hợp lệ", khóa nút đặt', async () => {
    vi.spyOn(shopApi, 'quote').mockRejectedValue(new ApiError('RESOURCE_NOT_FOUND', 'Không tìm thấy địa chỉ giao hàng #1', 404));
    renderCheckout();
    expect(await screen.findByRole('alert')).toHaveTextContent('Địa chỉ giao hàng không hợp lệ');
    expect(placeBtn()).toBeDisabled();
  });

  it('chế độ hỗn hợp (đặt đơn thật, pay còn mock): đặt xong KHÔNG gọi pay, sang chi tiết đơn PENDING_PAYMENT kèm "Cổng thanh toán chưa mở (T65)"', async () => {
    vi.mocked(paymentGatewayClosed).mockReturnValue(true);
    const pay = vi.spyOn(paymentApi, 'pay');
    const { user } = renderCheckout();
    await quoted();
    await user.click(placeBtn());
    expect(await screen.findByText('Chi tiết đơn')).toBeInTheDocument();
    expect(await screen.findByText(/Cổng thanh toán chưa mở \(T65\)/)).toBeInTheDocument();
    expect(pay).not.toHaveBeenCalled();
    expect(screen.getByTestId('url')).toHaveTextContent(/^\/order\/\d+$/);
    expect((await shopApi.getCart()).items).toEqual([]);
    expect((await shopApi.listMyOrders({ size: 1 })).content[0]).toMatchObject({ status: 'PENDING_PAYMENT', total: 516_000 });
  });

  it('đã đặt nhưng mở cổng thất bại (409): báo lỗi và đưa tới chi tiết đơn để thanh toán lại', async () => {
    vi.spyOn(paymentApi, 'pay').mockRejectedValueOnce(new ApiError('INVALID_STATE_TRANSITION', 'Đơn hàng đang có giao dịch chờ thanh toán TT-1', 409));
    const { user } = renderCheckout();
    await quoted();
    await user.click(placeBtn());
    expect(await screen.findByText('Chi tiết đơn')).toBeInTheDocument();
    expect(await screen.findByText(/chưa mở được cổng thanh toán: Đơn hàng đang có giao dịch chờ thanh toán TT-1/)).toBeInTheDocument();
  });

  it('thiếu hàng ở mọi chi nhánh: báo rõ, không chọn được chi nhánh và khóa nút đặt', async () => {
    await shopApi.setCartItem(1, { quantity: 99 });
    renderCheckout();
    expect(await screen.findByText(/chưa có chi nhánh nào còn đủ hàng/)).toBeInTheDocument();
    expect(screen.queryByRole('radio', { name: /PetCare Cầu Giấy/ })).not.toBeInTheDocument();
    expect(placeBtn()).toBeDisabled();
  });

  it('chưa có địa chỉ nào: hướng dẫn thêm vào sổ địa chỉ, khóa nút đặt', async () => {
    vi.spyOn(profileApi, 'addresses').mockResolvedValue([]);
    renderCheckout();
    expect(await screen.findByText('Bạn chưa có địa chỉ nào trong sổ địa chỉ.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Thêm địa chỉ trong sổ địa chỉ' })).toHaveAttribute('href', '/account/addresses');
    expect(placeBtn()).toBeDisabled();
  });

  it('giỏ rỗng (khachmoi@): khung giỏ trống thay cho form', async () => {
    await loginAs('khachmoi@petcare.vn');
    renderCheckout();
    expect(await screen.findByText('Giỏ hàng trống')).toBeInTheDocument();
    expect(screen.queryByRole('radio')).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Khám phá cửa hàng' })).toHaveAttribute('href', '/shop');
  });
});
