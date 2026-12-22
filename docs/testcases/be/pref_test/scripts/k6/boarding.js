// boarding — scenarioes/boarding.md
import http from 'k6/http';
import {
  scenario, api, support, data, need, ensure, collect, think, pick, weighted, randInt, customer, staffToken,
  receptionistToken, managerToken, setupParams, BASE_URL, IDS, PREF, vnToday, vnDateOffset,
} from './lib/pref.js';

const APIS = {
  'LT-01': ['GET', '/api/branches/{branchId}/boarding-availability', 'read', [200]],
  'LT-02': ['POST', '/api/boarding-bookings', 'write', [201]],
  'LT-03': ['GET', '/api/boarding-bookings', 'read', [200], ['khach', 'quay']],
  'LT-04': ['GET', '/api/boarding-bookings/{bookingId}', 'read', [200]],
  'LT-05': ['POST', '/api/boarding-bookings/{bookingId}/cancel', 'write', [200]],
  'LT-06': ['GET', '/api/boarding-bookings/{bookingId}/check-in-readiness', 'read', [200]],
  'LT-07': ['POST', '/api/boarding-bookings/{bookingId}/check-in', 'write', [200]],
  'LT-08': ['POST', '/api/boarding-bookings/{bookingId}/start-checkout', 'write', [200]],
  'LT-09': ['POST', '/api/boarding-bookings/{bookingId}/hand-over', 'write', [200]],
  'LT-10': ['GET', '/api/boarding-bookings/{bookingId}/care-logs', 'read', [200]],
  'LT-11': ['POST', '/api/boarding-bookings/{bookingId}/care-logs', 'write', [201]],
  'LT-12': ['GET', '/api/kennels', 'read', [200]],
};

// ---------------------------------------------------------------- A. khách đặt online rồi hủy (kh0001–kh0200)

let undone = null; // đặt chỗ hủy lỗi ở lượt trước: hủy lại trước khi đặt mới, nếu không thú bị trùng ngày (BR-LT-02)

function onlineFlow(ctx) {
  const me = customer(ctx.j + 1);
  const { token } = me;
  const pet = me.pets[0];
  const kennelTypeId = PREF.kennelTypes[pet.species];
  const cancel = (bookingId) => need(api('LT-05', { token, params: { bookingId }, body: { reason: 'Đo tải' } }), 200);
  if (undone) {
    cancel(undone);
    undone = null;
    think();
  }
  let stay;
  for (let i = 0; i < 2; i++) {
    const from = randInt(3, 50);
    stay = { checkInDate: vnDateOffset(from), checkOutDate: vnDateOffset(from + randInt(1, 4)) };
    need(api('LT-01', { token, params: { branchId: ctx.branch.id }, query: { kennelTypeId, ...stay } }), 200);
    think();
  }
  const { booking } = need(api('LT-02', { token, body: { petId: pet.id, branchId: ctx.branch.id, kennelTypeId, ...stay } }), 201);
  undone = booking.bookingId;
  think();
  api('LT-04', { token, params: { bookingId: booking.bookingId } });
  think();
  api('LT-03', { variant: 'khach', token, query: { page: 0, size: 20 } });
  think();
  cancel(booking.bookingId);
  undone = null;
  think();
}

// ---------------------------------------------------------------- B. quầy nhận và trả (thú của kh0201–kh0400)

// Bước kế tiếp của VU. Luồng hỏng giữa chừng thì lượt sau làm tiếp, vì thú và chuồng vẫn đang bị giữ.
const NEW = { step: 'book' };
let stay = { ...NEW };

const openShift = (token) => support('POST', '/api/cashier-shifts', [201, 409], { token, body: { afterHours: false } });

function counterFlow(ctx) {
  const owner = customer(201 + ctx.j);
  const pet = owner.pets[0];
  const desk = receptionistToken(ctx);
  const carer = staffToken(ctx.branch.caretakers[ctx.k % ctx.branch.caretakers.length]);
  const params = () => ({ bookingId: stay.bookingId });

  if (stay.step === 'book') {
    const { booking } = need(api('LT-02', {
      token: desk,
      body: { petId: pet.id, branchId: ctx.branch.id, kennelTypeId: PREF.kennelTypes[pet.species], checkInDate: vnToday(), checkOutDate: vnDateOffset(1) },
    }), 201);
    stay = { step: 'checkIn', bookingId: booking.bookingId };
    think();
  }
  if (stay.step === 'checkIn') {
    const ready = need(api('LT-06', { token: desk, params: params() }), 200);
    ensure(ready.canCheckIn, `chưa đủ điều kiện nhận: ${JSON.stringify(ready.vaccineGaps)}`);
    think();
    need(api('LT-07', {
      token: desk, params: params(),
      body: {
        // Chuồng riêng của VU: lấy chuồng đầu danh sách LT-06 thì các VU tranh nhau và nhận 400 BR-LT-08
        kennelId: PREF.kennels[ctx.branch.id][pet.species][ctx.k],
        weightKg: pet.species === 'CAT' ? randInt(30, 50) / 10 : randInt(50, 90) / 10,
        healthCondition: 'Khỏe mạnh, ăn uống bình thường', emergencyPhone: '0912345678',
      },
    }), 200);
    stay.step = 'care';
    think();
  }
  if (stay.step === 'care') {
    for (let i = 0; i < 2; i++) {
      need(api('LT-11', {
        token: carer, params: params(),
        body: { eating: 'Ăn hết khẩu phần', drinking: 'Bình thường', hygiene: 'Bình thường', activity: 'Chạy nhảy tốt', photoUrls: [], isAbnormal: false },
      }), 201);
      think();
    }
    api('LT-10', { token: owner.token, params: params() });
    think();
    stay.step = 'checkout';
  }
  if (stay.step === 'checkout') {
    const { orderId, amount } = need(api('LT-08', { token: desk, params: params() }), 200);
    stay = { ...stay, step: 'pay', orderId, amount };
    think();
  }
  if (stay.step === 'pay') {
    collect((accept) => support('POST', '/api/payments', [201], {
      token: desk, accept, body: { orderIds: [stay.orderId], method: 'CASH', amount: stay.amount },
    }), () => openShift(desk));
    stay.step = 'handOver';
    think();
  }
  need(api('LT-09', { token: desk, params: params() }), 200);
  stay = { ...NEW };
  think();
}

// ---------------------------------------------------------------- C. chỉ xem

let seen = [];

function viewFlow(ctx) {
  const token = [receptionistToken(ctx), managerToken(ctx), staffToken(pick(ctx.branch.caretakers))][ctx.k % 3];
  let action = weighted([[40, 'kennels'], [40, 'list'], [20, 'detail']]);
  if (ctx.iter < 2) action = ['kennels', 'list'][ctx.iter];
  if (action === 'detail' && seen.length === 0) action = 'list';
  if (action === 'kennels') {
    api('LT-12', { token });
  } else if (action === 'list') {
    const query = Math.random() < 0.5 ? { inStay: true } : { from: vnDateOffset(-60), to: vnToday() };
    const res = api('LT-03', { variant: 'quay', token, query: { ...query, page: 0, size: 20 } });
    seen = (data(res).content || []).map((b) => b.bookingId);
  } else {
    api('LT-04', { token, params: { bookingId: pick(seen) } });
  }
  think();
}

/** Mở sẵn ca thu ngân cho mọi lễ tân (201), ca đã mở thì 409. */
function openAllShifts() {
  IDS.branches.forEach((b) => {
    const responses = http.batch(b.receptionists.map((email) => ['POST', `${BASE_URL}/api/cashier-shifts`,
      JSON.stringify({ afterHours: false }), setupParams(staffToken(email))]));
    responses.forEach((res) => {
      if (res.status !== 201 && res.status !== 409) throw new Error(`Không mở được ca: ${res.status} ${res.body}`);
    });
  });
}

const s = scenario({
  module: 'boarding', apis: APIS, prepare: openAllShifts,
  flows: [
    { name: 'dat-online', vus: 200, run: onlineFlow },
    { name: 'nhan-tra', vus: 200, run: counterFlow },
    { name: 'xem', vus: 100, run: viewFlow },
  ],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
