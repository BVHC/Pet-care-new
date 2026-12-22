// identity — scenarioes/identity.md. Luồng A tự đăng nhập bằng phiên riêng; luồng B dùng token tạo trước.
import {
  scenario, api, need, think, pick, weighted, randInt, customerEmail, staffToken, receptionistToken, managerToken,
  vetOf, IDS, PASSWORD,
} from './lib/pref.js';

const APIS = {
  'ID-01': ['POST', '/api/auth/login', 'auth', [200]],
  'ID-02': ['POST', '/api/auth/refresh', 'auth', [200]],
  'ID-03': ['POST', '/api/auth/logout', 'auth', [204]],
  'ID-04': ['GET', '/api/me', 'read', [200]],
  'ID-05': ['GET', '/api/public/vets', 'read', [200]],
  'ID-06': ['GET', '/api/staff', 'read', [200]],
  'ID-07': ['GET', '/api/staff/assignable', 'read', [200]],
};

function customerFlow({ j }) {
  let session = need(api('ID-01', { body: { email: customerEmail(j + 1), password: PASSWORD } }), 200);
  think();
  ['me', 'vets', 'me', 'vets', 'me', 'vets', 'me', 'me'].forEach((step) => {
    if (step === 'me') api('ID-04', { token: session.accessToken });
    else api('ID-05', { query: { branchId: pick(IDS.branches).id } });
    think();
  });
  session = need(api('ID-02', { body: { refreshToken: session.refreshToken } }), 200);
  think();
  for (let i = 0; i < 3; i++) {
    api('ID-04', { token: session.accessToken });
    think();
  }
  need(api('ID-03', { token: session.accessToken }), 204);
  think();
}

function staffFlow(ctx) {
  switch (weighted([[40, 'assignable'], [35, 'staff'], [25, 'me']])) {
    case 'assignable':
      api('ID-07', { token: receptionistToken(ctx), query: { role: 'VET' } });
      break;
    case 'staff':
      api('ID-06', {
        token: managerToken(ctx),
        query: { page: randInt(0, 1), size: 20, q: Math.random() < 0.3 ? pick(['Lễ tân', 'Bác sĩ', 'Chăm sóc']) : null },
      });
      break;
    default:
      api('ID-04', { token: staffToken(vetOf(ctx).email) });
  }
  think();
}

const s = scenario({
  module: 'identity', apis: APIS,
  flows: [{ name: 'khach', vus: 400, run: customerFlow }, { name: 'nhan-vien', vus: 100, run: staffFlow }],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
