// shop — scenarioes/shop.md
import {
  scenario, api, need, ensure, think, weighted, randInt, pickGoods, customer, receptionistToken, managerToken,
} from './lib/pref.js';

const APIS = {
  'SH-01': ['GET', '/api/me/cart', 'read', [200]],
  'SH-02': ['PUT', '/api/me/cart/items/{productId}', 'write', [200]],
  'SH-03': ['GET', '/api/me/online-orders/fulfillment-branches', 'read', [200]],
  'SH-04': ['GET', '/api/me/online-orders/quote', 'read', [200]],
  'SH-05': ['POST', '/api/me/online-orders', 'write', [201]],
  'SH-06': ['GET', '/api/me/online-orders', 'read', [200]],
  'SH-07': ['POST', '/api/me/online-orders/{onlineOrderId}/cancel', 'write', [200]],
  'SH-08': ['POST', '/api/me/online-orders/{onlineOrderId}/confirm-received', 'write', [200]],
  'SH-09': ['GET', '/api/online-orders', 'read', [200]],
  'SH-10': ['POST', '/api/online-orders/{onlineOrderId}/confirm-transfer', 'write', [200]],
  'SH-11': ['POST', '/api/online-orders/{onlineOrderId}/start-processing', 'write', [200]],
  'SH-12': ['POST', '/api/online-orders/{onlineOrderId}/ship', 'write', [200]],
  'SH-13': ['POST', '/api/online-orders/{onlineOrderId}/mark-delivered', 'write', [200]],
};
const CART_LIMIT = 30; // CartService.MAX_LINES
let cartLines = 0; // số dòng còn trong giỏ: > 0 ở đầu lượt nếu lần đặt trước lỗi

function buyFlow(ctx) {
  const me = customer(ctx.j + 1);
  const { token } = me;
  const desk = receptionistToken(ctx);
  const branchId = ctx.branch.id;

  const chosen = new Set();
  const wanted = Math.min(randInt(1, 4), CART_LIMIT - cartLines);
  while (chosen.size < wanted) chosen.add(pickGoods(100, 0.7));
  chosen.forEach((productId) => {
    const cart = need(api('SH-02', { token, params: { productId }, body: { quantity: randInt(1, 3) } }), 200);
    cartLines = (cart.items || []).length;
    think();
  });
  api('SH-01', { token });
  think();
  const branches = need(api('SH-03', { token }), 200);
  ensure(Array.isArray(branches) && branches.some((b) => b.branchId === branchId), 'chi nhánh của VU không đủ hàng');
  think();
  need(api('SH-04', { token, query: { branchId, addressId: me.addressId } }), 200);
  think();

  // Hai lượt đầu lần lượt VietQR rồi COD, để chạy thử 1 VU cũng qua cả hai nhánh
  const vietQr = ctx.iter < 2 ? ctx.iter === 0 : Math.random() < 0.75;
  const { onlineOrderId } = need(api('SH-05', {
    token, body: { branchId, addressId: me.addressId, paymentMethod: vietQr ? 'VIETQR' : 'COD' },
  }), 201);
  cartLines = 0;
  const params = { onlineOrderId };
  think();

  if (vietQr) {
    need(api('SH-10', { token: desk, params }), 200);
    think();
    need(api('SH-11', { token: desk, params }), 200);
    think();
    need(api('SH-12', { token: desk, params, body: { carrier: 'Giao hàng Perf', trackingCode: `PF${onlineOrderId}` } }), 200);
    think();
    need(api('SH-13', { token: desk, params }), 200);
    think();
    need(api('SH-08', { token, params }), 200);
  } else {
    need(api('SH-07', { token, params, body: { reason: 'Đo tải' } }), 200);
  }
  think();
  api('SH-06', { token, query: { page: 0, size: 20 } });
  think();
}

function viewFlow(ctx) {
  const { token } = customer(401 + ctx.j);
  switch (weighted([[60, 'staff'], [20, 'cart'], [20, 'orders']])) {
    case 'staff':
      api('SH-09', {
        token: ctx.k % 5 === 4 ? managerToken(ctx) : receptionistToken(ctx),
        query: { status: Math.random() < 0.5 ? 'DELIVERED' : null, page: 0, size: 20 },
      });
      break;
    case 'cart':
      api('SH-01', { token });
      break;
    default:
      api('SH-06', { token, query: { page: 0, size: 20 } });
  }
  think();
}

const s = scenario({
  module: 'shop', apis: APIS,
  flows: [{ name: 'mua-hang', vus: 400, run: buyFlow }, { name: 'xem', vus: 100, run: viewFlow }],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
