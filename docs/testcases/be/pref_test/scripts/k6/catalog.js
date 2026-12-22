// catalog — scenarioes/catalog.md
import {
  scenario, api, think, pick, weighted, randInt, pickGoods, staffToken, receptionistToken, vetOf, IDS,
} from './lib/pref.js';

const APIS = {
  'SP-01': ['GET', '/api/public/services', 'read', [200]],
  'SP-02': ['GET', '/api/public/product-categories', 'read', [200]],
  'SP-03': ['GET', '/api/public/products', 'read', [200], ['cache', 'q']],
  'SP-04': ['GET', '/api/public/products/{productId}', 'read', [200]],
  'SP-05': ['GET', '/api/products', 'read', [200]],
  'SP-06': ['GET', '/api/products/{productId}', 'read', [200]],
  'SP-07': ['GET', '/api/product-categories', 'read', [200]],
};
const KEYWORDS = ['Pate', 'Hạt', 'Sữa tắm', 'Vòng cổ'];
/** Ba danh mục hàng thường; hai danh mục cuối (thuốc, vaccine) không có hàng bán online. */
const GOODS_CATEGORIES = IDS.categories.slice(0, 3);

function visitorFlow() {
  api('SP-02');
  think();
  if (Math.random() < 0.3) {
    api('SP-01', { query: { branchId: Math.random() < 0.5 ? pick(IDS.branches).id : null } });
    think();
  }
  for (let i = 0; i < 3; i++) {
    const mode = weighted([[55, 'page'], [20, 'category'], [25, 'q']]);
    if (mode === 'q') {
      api('SP-03', { variant: 'q', query: { q: pick(KEYWORDS), page: 0, size: 20 } });
    } else {
      const page = Math.random() < 0.7 ? randInt(0, 2) : randInt(3, 9);
      api('SP-03', {
        variant: 'cache',
        query: mode === 'page' ? { page, size: 20 } : { categoryId: pick(GOODS_CATEGORIES), page: 0, size: 20 },
      });
    }
    think();
  }
  for (let i = 0; i < 2; i++) {
    api('SP-04', { params: { productId: pickGoods(50, 0.8) } });
    think();
  }
}

function staffFlow(ctx) {
  const token = ctx.k % 4 === 3 ? staffToken(vetOf(ctx).email) : receptionistToken(ctx);
  switch (weighted([[60, 'list'], [30, 'detail'], [10, 'categories']])) {
    case 'list':
      api('SP-05', {
        token,
        query: { retailOnly: true, size: 20, ...(Math.random() < 0.5 ? { page: 0, q: pick(KEYWORDS) } : { page: randInt(0, 9) }) },
      });
      break;
    case 'detail':
      api('SP-06', { token, params: { productId: pick(IDS.goods) } });
      break;
    default:
      api('SP-07', { token });
  }
  think();
}

const s = scenario({
  module: 'catalog', apis: APIS,
  flows: [{ name: 'xem-hang', vus: 400, run: visitorFlow }, { name: 'nhan-vien', vus: 100, run: staffFlow }],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
