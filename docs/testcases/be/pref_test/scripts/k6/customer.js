// customer — scenarioes/customer.md
import {
  scenario, api, data, think, pick, weighted, randInt, customer, staffToken, receptionistToken, vetOf, IDS, vnDateOffset,
} from './lib/pref.js';

const APIS = {
  'KH-01': ['GET', '/api/customers', 'read', [200], ['phone', 'name', 'petName']],
  'KH-02': ['POST', '/api/customers', 'write', [201]],
  'KH-03': ['GET', '/api/customers/{customerId}', 'read', [200]],
  'KH-04': ['GET', '/api/me/customer-profile', 'read', [200]],
  'KH-05': ['GET', '/api/me/addresses', 'read', [200]],
  'KH-06': ['POST', '/api/me/addresses', 'write', [201]],
  'KH-07': ['GET', '/api/me/pets', 'read', [200]],
  'KH-08': ['POST', '/api/me/pets', 'write', [201]],
  'KH-09': ['GET', '/api/pets/{petId}', 'read', [200]],
  'KH-10': ['PATCH', '/api/pets/{petId}', 'write', [200]],
  'KH-11': ['GET', '/api/pets/{petId}/weights', 'read', [200]],
};
const ACTIONS = [[28, 'KH-07'], [20, 'KH-09'], [15, 'KH-04'], [13, 'KH-05'], [12, 'KH-11'], [8, 'KH-10'], [2, 'KH-08'],
  [2, 'KH-06']];
const COLORS = ['Nâu', 'Trắng', 'Đen', 'Vàng', 'Xám', 'Tam thể'];
const digits = (n, width) => String(n).padStart(width, '0');

function customerAction(code, j) {
  const me = customer(j + 1);
  const params = { petId: pick(me.pets).id };
  switch (code) {
    case 'KH-06':
      return api(code, {
        token: me.token,
        body: { receiverName: 'Người nhận Perf', receiverPhone: `08${digits(j, 8)}`, addressLine: `${randInt(1, 999)} Đường Đo Tải`,
          ward: 'Phường Perf', province: 'Hà Nội', isDefault: false },
      });
    case 'KH-08':
      return api(code, {
        token: me.token,
        body: { name: `Perf ${j}-${randInt(1, 99999)}`, species: 'DOG', sex: 'MALE', breed: 'Poodle', birthDate: vnDateOffset(-730) },
      });
    case 'KH-09':
    case 'KH-11':
      return api(code, { token: me.token, params });
    case 'KH-10':
      return api(code, { token: me.token, params, body: { color: pick(COLORS) } });
    default:
      return api(code, { token: me.token });
  }
}

function customerFlow({ j, iter }) {
  // 8 lượt đầu đi qua đủ 8 thao tác để API tỉ lệ 2 % cũng được gọi khi chạy thử 1 VU; sau đó theo tỉ lệ
  customerAction(iter < ACTIONS.length ? ACTIONS[iter][1] : weighted(ACTIONS), j);
  think();
}

function counterFlow(ctx) {
  const isVet = ctx.k % 4 === 3;
  const token = isVet ? staffToken(vetOf(ctx).email) : receptionistToken(ctx);
  const variant = weighted([[50, 'phone'], [30, 'name'], [20, 'petName']]);
  const value = { phone: IDS.searchPhones, name: IDS.searchNames, petName: IDS.searchPetNames }[variant];
  const found = data(api('KH-01', { variant, token, query: { [variant]: pick(value), page: 0, size: 20 } })).content || [];
  think();
  if (found.length > 0) {
    const profile = data(api('KH-03', { token, params: { customerId: pick(found).customerId } }));
    think();
    if ((profile.pets || []).length > 0) {
      api('KH-09', { token, params: { petId: pick(profile.pets).petId } });
      think();
    }
  }
  if (isVet) {
    if (Math.random() < 0.3) {
      api('KH-11', { token, params: { petId: pick(IDS.historyPets) } });
      think();
    }
  } else if (ctx.iter === 0 || Math.random() < 0.15) {
    api('KH-02', { token, body: { fullName: `Khách Perf ${ctx.j}`, phone: `07${digits(ctx.j, 3)}${digits(randInt(0, 99999), 5)}` } });
    think();
  }
}

const s = scenario({
  module: 'customer', apis: APIS,
  flows: [{ name: 'khach', vus: 300, run: customerFlow }, { name: 'quay', vus: 200, run: counterFlow }],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
