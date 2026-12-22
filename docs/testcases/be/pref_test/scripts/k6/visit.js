// visit — scenarioes/visit.md
import {
  scenario, api, support, data, need, ensure, think, pick, weighted, randInt, customer, staffToken, receptionistToken,
  managerToken, vetOf, IDS, vnToday, vnDateOffset,
} from './lib/pref.js';

const APIS = {
  'KB-01': ['POST', '/api/visits', 'write', [201]],
  'KB-02': ['GET', '/api/visits', 'read', [200], ['chua-xong', 'theo-ngay']],
  'KB-03': ['GET', '/api/visits/{visitId}', 'read', [200]],
  'KB-04': ['POST', '/api/visits/{visitId}/assign', 'write', [200]],
  'KB-05': ['POST', '/api/visits/{visitId}/call', 'write', [200]],
  'KB-06': ['GET', '/api/me/queue', 'read', [200]],
  'KB-07': ['GET', '/api/visits/{visitId}/medical-record', 'read', [200]],
  'KB-08': ['PUT', '/api/visits/{visitId}/medical-record', 'write', [200]],
  'KB-09': ['POST', '/api/visits/{visitId}/weight', 'write', [201]],
  'KB-10': ['POST', '/api/visits/{visitId}/prescriptions', 'write', [201]],
  'KB-11': ['GET', '/api/visits/{visitId}/vaccination-options', 'read', [200]],
  'KB-12': ['POST', '/api/visits/{visitId}/vaccinations', 'write', [201]],
  'KB-13': ['POST', '/api/visits/{visitId}/complete', 'write', [200]],
  'KB-14': ['GET', '/api/pets/{petId}/health-record', 'read', [200]],
};

function visitFlow(ctx) {
  const desk = receptionistToken(ctx);
  const vetInfo = vetOf(ctx);
  const vet = staffToken(vetInfo.email);
  // Hai lượt đầu lần lượt là tiêm rồi khám, để chạy thử 1 VU cũng qua cả hai nhánh
  const vaccine = ctx.iter < 2 ? ctx.iter === 0 : Math.random() < 0.4;

  const { pet } = need(support('POST', '/api/me/pets', [201], {
    token: customer(ctx.j + 1).token,
    body: { name: `Perf ${ctx.j}-${ctx.iter}`, species: 'DOG', sex: 'MALE', breed: 'Poodle', birthDate: vnDateOffset(-730) },
  }), 201);
  think();

  const { visitId } = need(api('KB-01', {
    token: desk, body: { petId: pet.petId, serviceId: vaccine ? IDS.services.vaccine : pick(IDS.services.exam) },
  }), 201);
  const params = { visitId };
  think();
  need(api('KB-04', { token: desk, params, body: { assigneeId: vetInfo.id } }), 200);
  think();
  api('KB-06', { token: vet });
  think();
  need(api('KB-05', { token: vet, params }), 200);
  think();
  api('KB-03', { token: vet, params });
  api('KB-07', { token: vet, params });
  think();
  need(api('KB-09', { token: vet, params, body: { weightKg: randInt(30, 200) / 10 } }), 201);
  think();

  if (vaccine) {
    const vaccineTypeId = pick(IDS.vaccineTypes).id;
    const options = need(api('KB-11', { token: vet, params, query: { vaccineTypeId } }), 200);
    const inStock = (options.products || []).filter((p) => p.availableQuantity > 0);
    ensure(inStock.length > 0 && options.suggestedProtocolId, 'KB-11 không gợi ý phác đồ hoặc vaccine còn hàng');
    think();
    need(api('KB-12', {
      token: vet, params, body: { vaccineTypeId, protocolId: options.suggestedProtocolId, productId: pick(inStock).productId },
    }), 201);
    think();
    need(api('KB-08', { token: vet, params, body: { examination: 'Thân nhiệt 38,5°C, đủ điều kiện tiêm' } }), 200);
  } else {
    need(api('KB-08', {
      token: vet, params,
      body: { examination: 'Nôn nhẹ, thân nhiệt 39°C', diagnosis: 'Viêm dạ dày ruột cấp', treatmentPlan: 'Kháng sinh 5 ngày' },
    }), 200);
    think();
    need(api('KB-10', {
      token: vet, params, body: { productId: pick(IDS.drugs), quantity: 2, dosageInstructions: 'Uống 1 viên × 2 lần/ngày sau ăn' },
    }), 201);
  }
  think();
  need(api('KB-13', { token: vet, params }), 200);
  think();
}

let seen = [];

function viewFlow(ctx) {
  let action = weighted([[45, 'list'], [20, 'queue'], [25, 'health'], [10, 'detail']]);
  if (action === 'detail' && seen.length === 0) action = 'list';
  const desk = ctx.k % 5 === 4 ? managerToken(ctx) : receptionistToken(ctx);
  const vet = staffToken(vetOf(ctx).email);
  if (action === 'list') {
    const byDate = Math.random() < 0.3;
    const res = api('KB-02', { variant: byDate ? 'theo-ngay' : 'chua-xong', token: desk, query: byDate ? { date: vnToday() } : null });
    const rows = data(res);
    if (Array.isArray(rows)) seen = rows.slice(-20).map((v) => v.visitId);
  } else if (action === 'queue') {
    api('KB-06', { token: vet });
  } else if (action === 'health') {
    api('KB-14', { token: vet, params: { petId: pick(IDS.historyPets) } });
  } else {
    api('KB-03', { token: desk, params: { visitId: pick(seen) } });
  }
  think();
}

const s = scenario({
  module: 'visit', apis: APIS,
  flows: [{ name: 'kham', vus: 350, run: visitFlow }, { name: 'xem', vus: 150, run: viewFlow }],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
