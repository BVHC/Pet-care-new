// payment (gồm thu ngân) — scenarioes/payment.md. Sau khi chạy phải đối soát: seed_pref.py --doi-soat
import { sleep } from 'k6';
import {
  scenario, api, support, data, need, ensure, collect, think, pick, randInt, pickGoods, customer, receptionistToken,
  PREF, SMOKE,
} from './lib/pref.js';

const APIS = {
  'TT-01': ['POST', '/api/me/online-orders/{onlineOrderId}/pay', 'write', [201]],
  'TT-02': ['GET', '/api/me/payment-transactions/{transactionId}', 'read', [200]],
  'TT-03': ['POST', '/api/public/payment-gateway/sepay-webhook', 'write', [200]],
  'TT-04': ['POST', '/api/cashier-shifts', 'write', [201, 409]],
  'TT-05': ['GET', '/api/me/cashier-shift', 'read', [200]],
  'TT-06': ['GET', '/api/orders', 'read', [200]],
  'TT-07': ['GET', '/api/orders/{orderId}', 'read', [200]],
  'TT-08': ['POST', '/api/orders/{orderId}/lines', 'write', [201]],
  'TT-09': ['POST', '/api/payments/preview', 'read', [200]],
  'TT-10': ['POST', '/api/payments', 'write', [201]],
  'TT-11': ['GET', '/api/payments/{paymentId}', 'read', [200]],
};
// Khớp docker-compose.pref.yml; giá trị giả, không gọi ra ngoài
const SEPAY_KEY = __ENV.SEPAY_KEY || 'pref-fake-sepay-key';
const ACCOUNT_NO = __ENV.VIETQR_ACCOUNT_NO || '0000000000';

// ---------------------------------------------------------------- A. trả online VietQR (kh0001–kh0200)

function onlineFlow(ctx) {
  const me = customer(ctx.j + 1);
  const { token } = me;
  const lines = randInt(1, 2);
  for (let i = 0; i < lines; i++) {
    need(support('PUT', '/api/me/cart/items/{productId}', [200], {
      token, params: { productId: pickGoods(100, 0.7) }, body: { quantity: randInt(1, 3) },
    }), 200);
    think();
  }
  const { onlineOrderId } = need(support('POST', '/api/me/online-orders', [201], {
    token, body: { branchId: ctx.branch.id, addressId: me.addressId, paymentMethod: 'VIETQR' },
  }), 201);
  think();

  const session = need(api('TT-01', { token, params: { onlineOrderId } }), 201);
  const params = { transactionId: session.transactionId };
  for (let i = 0; i < 2; i++) {
    sleep(3);
    const { status } = need(api('TT-02', { token, params }), 200);
    ensure(status === 'PENDING', `giao dịch ${session.code} phải PENDING, đang ${status}`);
  }

  const ack = api('TT-03', {
    headers: { Authorization: `Apikey ${SEPAY_KEY}` },
    body: {
      id: Date.now() * 1000 + ctx.j, accountNumber: ACCOUNT_NO, content: session.code, transferType: 'in',
      transferAmount: session.amount,
    },
  });
  // Webhook trả 200 cả khi bỏ qua giao dịch: phải xem message (payment.md §3). Phản hồi không bọc ApiResponse.
  need(ack, 200);
  const { message } = ack.json();
  ensure(message === 'CONFIRMED', `webhook không xác nhận ${session.code}: ${message}`);
  think();
  const { status } = need(api('TT-02', { token, params }), 200);
  ensure(status === 'SUCCEEDED', `giao dịch ${session.code} phải SUCCEEDED, đang ${status}`);
  think();
}

// ---------------------------------------------------------------- B. thu tại quầy (100 lễ tân, 3 VU / lễ tân)

let shiftReady = false;

function counterFlow(ctx) {
  const token = receptionistToken(ctx);
  const openShift = () => {
    const res = api('TT-04', { token, body: { afterHours: false } });
    ensure(res.status === 201 || res.status === 409, `không mở được ca: ${res.status}`);
  };
  if (!shiftReady) {
    openShift();
    shiftReady = true;
    think();
  }
  if (ctx.iter === 0 || Math.random() < 0.3) {
    api('TT-05', { token });
    think();
  }
  api('TT-06', { token, query: { status: 'PENDING', page: 0, size: 20 } });
  think();

  const { orderId } = need(support('POST', '/api/orders', [201], { token, body: { customerId: pick(PREF.counterCustomers) } }), 201);
  const params = { orderId };
  think();
  const lines = randInt(1, 3);
  for (let i = 0; i < lines; i++) {
    need(api('TT-08', { token, params, body: { lineType: 'GOODS', productId: pickGoods(100, 0.7), quantity: randInt(1, 3) } }), 201);
    think();
  }
  need(support('POST', '/api/orders/{orderId}/close', [200], { token, params }), 200);
  think();
  api('TT-07', { token, params });
  const preview = need(api('TT-09', { token, body: { orderIds: [orderId] } }), 200);
  think();
  const method = Math.random() < 0.6 ? 'CASH' : 'TRANSFER';
  const paid = collect((accept) => api('TT-10', {
    token, accept, body: { orderIds: [orderId], method, amount: preview.totalAmount },
  }), openShift);
  think();
  const receipt = data(api('TT-11', { token, params: { paymentId: paid.paymentId } }));
  if (SMOKE) ensure(receipt.amount === preview.totalAmount, 'phiếu thu khác số tiền đã xem trước');
  think();
}

const s = scenario({
  module: 'payment', apis: APIS,
  flows: [{ name: 'vietqr', vus: 200, run: onlineFlow }, { name: 'tai-quay', vus: 300, run: counterFlow }],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
