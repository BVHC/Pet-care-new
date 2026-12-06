// Ba kịch bản của tải hỗn hợp (ADR-0166 D17). Mỗi hàm là MỘT lượt của một user ảo; think time nằm trong hàm.
//
//   s1 — khách và khách vãng lai đọc: trang công khai + màn hình của khách (`kind=read`)
//   s2 — nhân viên đọc: lịch hẹn, hàng đợi, tra cứu khách, đơn chờ thu, tồn kho (`kind=read`)
//   s3 — luồng khám chính, ghi: thêm thú → đặt lịch → check-in → phân công → gọi → tiêm / khám → hoàn tất → thêm hàng
//        → xem trước → thu tiền (`kind=write`, trừ các GET phụ là `read`)

import exec from 'k6/execution';
import {
  IDS, req, data, must, think, pick, weighted, vnNow, vnToday, vnDateOffset, readCustomer, flowCustomer, branchOf,
  flowCompleted, flowFailed, FlowError, settings,
} from './common.js';
import { session } from './auth.js';

const vu = () => exec.vu.idInTest;

// ============================================================== S1

export function s1() {
  const me = session(readCustomer(vu()));
  const branch = branchOf(vu());
  const action = weighted([
    [20, 'products'], [10, 'product'], [5, 'categories'], [5, 'services'], [5, 'branches'], [8, 'articles'],
    [10, 'me'], [10, 'pets'], [12, 'unread'], [8, 'appointments'], [7, 'slots'],
  ]);
  switch (action) {
    case 'products':
      req('GET', '/api/public/products', {
        name: '/api/public/products',
        query: { page: Math.floor(Math.random() * 5), size: 20, q: Math.random() < 0.3 ? pick(['Pate', 'Hạt', 'Sữa']) : null },
      });
      break;
    case 'product':
      req('GET', `/api/public/products/${pick(IDS.goods)}`, { name: '/api/public/products/{id}' });
      break;
    case 'categories':
      req('GET', '/api/public/product-categories', { name: '/api/public/product-categories' });
      break;
    case 'services':
      req('GET', '/api/public/services', { name: '/api/public/services' });
      break;
    case 'branches':
      req('GET', '/api/public/branches', { name: '/api/public/branches' });
      break;
    case 'articles':
      req('GET', '/api/public/articles', { name: '/api/public/articles', query: { page: 0, size: 10 } });
      break;
    case 'me':
      me.call('GET', '/api/me', { name: '/api/me' });
      break;
    case 'pets':
      me.call('GET', '/api/me/pets', { name: '/api/me/pets' });
      break;
    case 'unread':
      me.call('GET', '/api/me/notifications/unread-count', { name: '/api/me/notifications/unread-count' });
      break;
    case 'appointments':
      me.call('GET', '/api/appointments', { name: '/api/appointments (customer)', query: { page: 0, size: 20 } });
      break;
    default:
      me.call('GET', `/api/branches/${branch.id}/available-slots`, {
        name: '/api/branches/{id}/available-slots',
        query: { serviceId: pick(IDS.services.exam), date: vnDateOffset(Math.floor(Math.random() * 7)) },
      });
  }
  think();
}

// ============================================================== S2

function staffEmail(v) {
  const branch = branchOf(v);
  const slot = v % 10;
  if (slot < 5) return { role: 'RECEPTIONIST', branch, email: branch.receptionists[v % branch.receptionists.length] };
  if (slot < 9) return { role: 'VET', branch, email: branch.vets[v % branch.vets.length].email };
  return { role: 'BRANCH_MANAGER', branch, email: branch.manager };
}

export function s2() {
  const staff = staffEmail(vu());
  const me = session(staff.email);
  const today = vnToday();
  const actions = {
    RECEPTIONIST: [[15, 'appointments'], [15, 'visits'], [12, 'customerPhone'], [10, 'customerName'],
      [12, 'ordersPending'], [8, 'inventory'], [8, 'products'], [8, 'shift'], [6, 'slots'], [6, 'pet']],
    VET: [[25, 'visits'], [25, 'queue'], [10, 'customerPet'], [20, 'health'], [10, 'inventory'], [10, 'products']],
    BRANCH_MANAGER: [[25, 'appointments'], [25, 'visits'], [20, 'ordersPending'], [15, 'ordersToday'],
      [15, 'belowMin']],
  }[staff.role];
  switch (weighted(actions)) {
    case 'appointments':
      me.call('GET', '/api/appointments', { name: '/api/appointments (staff)', query: { date: today, page: 0, size: 20 } });
      break;
    case 'visits':
      me.call('GET', '/api/visits', { name: '/api/visits', query: { date: today } });
      break;
    case 'queue':
      me.call('GET', '/api/me/queue', { name: '/api/me/queue' });
      break;
    case 'customerPhone':
      me.call('GET', '/api/customers', { name: '/api/customers?phone', query: { phone: pick(IDS.searchPhones) } });
      break;
    case 'customerName':
      me.call('GET', '/api/customers', { name: '/api/customers?name', query: { name: pick(IDS.searchNames), size: 20 } });
      break;
    case 'customerPet':
      me.call('GET', '/api/customers', { name: '/api/customers?petName', query: { petName: pick(IDS.searchPetNames), size: 20 } });
      break;
    case 'ordersPending':
      me.call('GET', '/api/orders', { name: '/api/orders?status', query: { status: 'PENDING', page: 0, size: 20 } });
      break;
    case 'ordersToday':
      me.call('GET', '/api/orders', { name: '/api/orders?date', query: { date: today, page: 0, size: 20 } });
      break;
    case 'inventory':
      me.call('GET', '/api/inventory', {
        name: '/api/inventory', query: { page: Math.floor(Math.random() * 3), size: 20, q: Math.random() < 0.4 ? 'Perf' : null },
      });
      break;
    case 'belowMin':
      me.call('GET', '/api/inventory', { name: '/api/inventory?belowMin', query: { belowMin: true, page: 0, size: 20 } });
      break;
    case 'products':
      me.call('GET', '/api/products', { name: '/api/products', query: { page: Math.floor(Math.random() * 5), size: 20 } });
      break;
    case 'shift':
      me.call('GET', '/api/me/cashier-shift', { name: '/api/me/cashier-shift', expect: [200, 204, 404] });
      break;
    case 'slots':
      me.call('GET', `/api/branches/${staff.branch.id}/available-slots`, {
        name: '/api/branches/{id}/available-slots', query: { serviceId: pick(IDS.services.exam), date: today },
      });
      break;
    case 'pet':
      me.call('GET', `/api/pets/${pick(IDS.historyPets)}`, { name: '/api/pets/{id}' });
      break;
    default:
      me.call('GET', `/api/pets/${pick(IDS.historyPets)}/health-record`, { name: '/api/pets/{id}/health-record' });
  }
  think();
}

// ============================================================== S3

/** Khung 30 phút kế tiếp bắt đầu sau ít nhất 90 s; null nếu quá 29 phút nữa (chưa vào cửa sổ check-in 30 phút). */
function nextSlot() {
  const now = vnNow();
  const earliest = new Date(now.getTime() + 90 * 1000);
  const slot = new Date(earliest.getTime());
  slot.setUTCSeconds(0, 0);
  if (slot.getUTCMinutes() % 30 !== 0 || slot.getTime() < earliest.getTime()) {
    slot.setUTCMinutes(Math.floor(slot.getUTCMinutes() / 30) * 30 + 30);
  }
  const minutesAway = (slot.getTime() - now.getTime()) / 60000;
  const sameDay = slot.toISOString().slice(0, 10) === now.toISOString().slice(0, 10);
  if (minutesAway > 29 || !sameDay) return null;
  return { date: slot.toISOString().slice(0, 10), start: slot.toISOString().slice(11, 16) };
}

const shiftOpened = {};

function ensureShift(receptionist) {
  if (shiftOpened[receptionist.email]) return;
  const res = receptionist.call('POST', '/api/cashier-shifts', {
    body: { afterHours: false }, kind: 'setup', name: '/api/cashier-shifts', expect: [201, 409],
  });
  if (res.status === 201 || res.status === 409) shiftOpened[receptionist.email] = true;
}

/** Thu tiền; ca bị ST13 tự chốt giữa chừng (400 BR-TG-01) thì mở ca mới rồi thu lại một lần. */
function pay(receptionist, orderId) {
  const preview = must(receptionist.call('POST', '/api/payments/preview', {
    body: { orderIds: [orderId] }, kind: 'read', name: '/api/payments/preview',
  }), [200], 'preview');
  const body = { orderIds: [orderId], method: 'CASH', amount: preview.totalAmount };
  let res = receptionist.call('POST', '/api/payments', { body, kind: 'write', name: '/api/payments', expect: [201, 400] });
  if (res.status === 400 && String(res.body).includes('BR-TG-01')) {
    shiftOpened[receptionist.email] = false;
    ensureShift(receptionist);
    res = receptionist.call('POST', '/api/payments', { body, kind: 'write', name: '/api/payments' });
  }
  must(res, [201], 'payment');
}

export function s3() {
  const v = vu();
  const branch = branchOf(v);
  const customer = session(flowCustomer(v));
  const receptionist = session(branch.receptionists[v % branch.receptionists.length]);
  const vetInfo = branch.vets[v % branch.vets.length];
  const vet = session(vetInfo.email);
  const fixedGoods = settings.goods;

  try {
    ensureShift(receptionist);
    const vaccinePath = Math.random() < 0.4;
    const serviceId = vaccinePath ? IDS.services.vaccine : pick(IDS.services.exam);

    // 1. Khách thêm thú (mỗi lượt một thú mới: BR-LH-05 cho mỗi thú 1 lịch MEDICAL / ngày)
    const pet = must(customer.call('POST', '/api/me/pets', {
      kind: 'write', name: '/api/me/pets', expect: [201],
      body: { name: `Perf ${v}-${exec.vu.iterationInScenario}`, species: 'DOG', sex: 'MALE', breed: 'Poodle',
        birthDate: vnDateOffset(-730) },
    }), [201], 'create pet').pet;
    think();

    // 2. Đặt lịch khung kế tiếp rồi check-in; ngoài cửa sổ check-in thì khách vãng lai (walk-in)
    // PERF_WALKIN=1: luôn đi đường khách vãng lai (thử nhánh này, hoặc đo check-in không qua đặt lịch)
    const slot = __ENV.PERF_WALKIN ? null : nextSlot();
    let visit;
    if (slot) {
      const appt = must(customer.call('POST', '/api/appointments', {
        kind: 'write', name: '/api/appointments', expect: [201],
        body: { branchId: branch.id, slotDate: slot.date, slotStart: slot.start, petId: pet.petId, serviceId },
      }), [201], 'book');
      think();
      visit = must(receptionist.call('POST', '/api/visits', {
        kind: 'write', name: '/api/visits (appointment)', expect: [201],
        body: { petId: pet.petId, appointmentId: appt.appointmentId },
      }), [201], 'check-in');
    } else {
      visit = must(receptionist.call('POST', '/api/visits', {
        kind: 'write', name: '/api/visits (walk-in)', expect: [201], body: { petId: pet.petId, serviceId },
      }), [201], 'walk-in');
    }
    const visitId = visit.visitId;
    const orderId = visit.orderId;
    think();

    // 3. Phân công rồi bác sĩ gọi
    must(receptionist.call('POST', `/api/visits/${visitId}/assign`, {
      kind: 'write', name: '/api/visits/{id}/assign', body: { assigneeId: vetInfo.id },
    }), [200], 'assign');
    must(vet.call('POST', `/api/visits/${visitId}/call`, { kind: 'write', name: '/api/visits/{id}/call' }), [200], 'call');
    think();

    // 4. Tiêm (trừ kho FEFO ngay) hoặc khám + kê đơn
    if (vaccinePath) {
      const type = pick(IDS.vaccineTypes);
      const options = must(vet.call('GET', `/api/visits/${visitId}/vaccination-options`, {
        name: '/api/visits/{id}/vaccination-options', query: { vaccineTypeId: type.id },
      }), [200], 'vaccination-options');
      const product = (options.products || []).find((p) => p.availableQuantity > 0);
      if (!product || !options.suggestedProtocolId) throw new FlowError('không có vaccine / phác đồ gợi ý');
      must(vet.call('POST', `/api/visits/${visitId}/vaccinations`, {
        kind: 'write', name: '/api/visits/{id}/vaccinations', expect: [201],
        body: { vaccineTypeId: type.id, protocolId: options.suggestedProtocolId, productId: product.productId },
      }), [201], 'vaccination');
      must(vet.call('PUT', `/api/visits/${visitId}/medical-record`, {
        kind: 'write', name: '/api/visits/{id}/medical-record', body: { examination: 'Thân nhiệt 38,5°C, đủ điều kiện tiêm' },
      }), [200], 'medical-record');
    } else {
      must(vet.call('PUT', `/api/visits/${visitId}/medical-record`, {
        kind: 'write', name: '/api/visits/{id}/medical-record',
        body: { examination: 'Nôn nhẹ, thân nhiệt 39°C', diagnosis: 'Viêm dạ dày ruột cấp', treatmentPlan: 'Kháng sinh 5 ngày' },
      }), [200], 'medical-record');
      think();
      must(vet.call('POST', `/api/visits/${visitId}/prescriptions`, {
        kind: 'write', name: '/api/visits/{id}/prescriptions', expect: [201],
        body: { productId: pick(IDS.drugs), quantity: 2, dosageInstructions: 'Uống 1 viên × 2 lần/ngày sau ăn' },
      }), [201], 'prescription');
    }
    think();
    must(vet.call('POST', `/api/visits/${visitId}/complete`, { kind: 'write', name: '/api/visits/{id}/complete' }),
      [200], 'complete');
    think();

    // 5. Lễ tân thêm hàng bán kèm, xem trước và thu tiền (trừ kho FEFO)
    must(receptionist.call('POST', `/api/orders/${orderId}/lines`, {
      kind: 'write', name: '/api/orders/{id}/lines', expect: [201],
      body: { lineType: 'GOODS', productId: fixedGoods || pick(IDS.goods), quantity: 1 + Math.floor(Math.random() * 3) },
    }), [201], 'order line');
    think();
    pay(receptionist, orderId);
    flowCompleted.add(1, { phase: settings.phase });
  } catch (e) {
    if (!(e instanceof FlowError)) throw e;
    flowFailed.add(1, { phase: settings.phase });
    if (__ENV.DEBUG) console.warn(`S3 VU ${v}: ${e.message}`);
  }
  think();
}
