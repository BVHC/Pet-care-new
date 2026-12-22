// appointment — scenarioes/appointment.md
import {
  scenario, api, data, need, ensure, think, pick, weighted, randInt, customer, receptionistToken, managerToken, IDS,
  vnToday, vnDateOffset,
} from './lib/pref.js';

const APIS = {
  'LH-01': ['GET', '/api/branches/{branchId}/available-slots', 'read', [200]],
  'LH-02': ['POST', '/api/appointments', 'write', [201]],
  'LH-03': ['GET', '/api/appointments', 'read', [200], ['khach', 'quay']],
  'LH-04': ['GET', '/api/appointments/{appointmentId}', 'read', [200]],
  'LH-05': ['POST', '/api/appointments/{appointmentId}/reschedule', 'write', [200]],
  'LH-06': ['POST', '/api/appointments/{appointmentId}/cancel', 'write', [200]],
};

function freeSlot(ctx, token, serviceId, slotDate) {
  const slots = need(api('LH-01', { token, params: { branchId: ctx.branch.id }, query: { serviceId, date: slotDate } }), 200);
  const free = (Array.isArray(slots) ? slots : []).filter((x) => x.status === 'AVAILABLE');
  ensure(free.length > 0, `không còn khung trống ngày ${slotDate}`);
  return { slotDate, slotStart: pick(free).slotStart };
}

function customerFlow(ctx) {
  const me = customer(ctx.j + 1);
  const { token } = me;
  const petId = me.pets[ctx.iter % me.pets.length].id;
  const serviceId = pick(IDS.services.exam);
  const first = randInt(2, 29);
  const second = 2 + ((first - 2 + randInt(1, 27)) % 28); // khác first, vẫn trong +2…+29

  const slot = freeSlot(ctx, token, serviceId, vnDateOffset(first));
  think();
  const other = freeSlot(ctx, token, serviceId, vnDateOffset(second));
  think();
  const { appointmentId } = need(api('LH-02', { token, body: { petId, branchId: ctx.branch.id, serviceId, ...slot } }), 201);
  const params = { appointmentId };
  think();
  api('LH-04', { token, params });
  think();
  api('LH-03', { variant: 'khach', token, query: { page: 0, size: 20 } });
  think();
  let moved = true;
  if (ctx.iter === 0 || Math.random() < 0.5) {
    moved = api('LH-05', { token, params, body: other }).status === 200;
    think();
  }
  // Đổi lịch lỗi vẫn phải hủy, để lịch không giữ chỗ của thú
  need(api('LH-06', { token, params, body: { reason: 'Đo tải' } }), 200);
  think();
  ensure(moved, 'đổi lịch lỗi');
}

let seen = []; // mã lịch thấy ở lần xem danh sách gần nhất của VU

function counterFlow(ctx) {
  const isManager = ctx.k % 5 === 4;
  const token = isManager ? managerToken(ctx) : receptionistToken(ctx);
  let action = weighted(isManager ? [[55, 'list'], [25, 'detail']] : [[55, 'list'], [25, 'detail'], [20, 'slots']]);
  if (action === 'detail' && seen.length === 0) action = 'list';
  if (action === 'list') {
    const res = api('LH-03', {
      variant: 'quay', token, query: { date: Math.random() < 0.5 ? vnToday() : vnDateOffset(1), page: 0, size: 20 },
    });
    seen = (data(res).content || []).map((x) => x.appointmentId);
  } else if (action === 'detail') {
    api('LH-04', { token, params: { appointmentId: pick(seen) } });
  } else {
    api('LH-01', { token, params: { branchId: ctx.branch.id }, query: { serviceId: pick(IDS.services.exam), date: vnDateOffset(randInt(0, 7)) } });
  }
  think();
}

const s = scenario({
  module: 'appointment', apis: APIS,
  flows: [{ name: 'khach', vus: 350, run: customerFlow }, { name: 'quay', vus: 150, run: counterFlow }],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
