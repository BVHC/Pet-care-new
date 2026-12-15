import axios, { type AxiosInstance, type AxiosResponse } from 'axios';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ruleIdOf } from '../api-error';
import { petAllergens } from './customer-pet.mock';
import { MOCK_PASSWORD } from './identity.mock';
import { installMockApi } from './mock-api';

// Dữ liệu mẫu: khach@petcare.vn = hồ sơ #1 (Mochi #1 có bệnh án, Bim #2 có mũi tiêm, Tôm #3 chưa phát sinh gì).
// Ba hồ sơ cùng SĐT 0905111222: #2 online của khachmoi@ (chờ quyết định liên kết), #3 tại quầy
// (Lu #4 đang có lượt khám mở), #4 tại quầy (Miu #5).

let client: AxiosInstance;

beforeEach(() => {
  client = axios.create();
  installMockApi(client);
});

async function as(email: string) {
  const res = await client.post('/api/auth/login', { email, password: MOCK_PASSWORD });
  return { headers: { Authorization: `Bearer ${res.data.data.accessToken}` } };
}
const desk = () => as('reception@store1.vn');
const vet = () => as('doctor@store1.vn');
const owner = () => as('khach@petcare.vn');

async function failure(request: Promise<unknown>): Promise<AxiosResponse> {
  try {
    await request;
  } catch (e) {
    if (axios.isAxiosError(e) && e.response) return e.response;
    throw e;
  }
  throw new Error('expected the request to fail');
}
const ruleOf = (res: AxiosResponse) => ruleIdOf(res.data.message);
const ids = (items: { customerId: number }[]) => items.map((c) => c.customerId);

describe('tra cứu khách & thú (UC23)', () => {
  it('một SĐT ra nhiều hồ sơ, email đã che, kèm thú cưng (BR-KH-10)', async () => {
    const res = await client.get('/api/customers', { params: { phone: '0905111222' }, ...(await vet()) });
    const items = res.data.data.content;
    expect(ids(items)).toEqual([2, 3, 4]);
    expect(items[0].maskedEmail).toBe('kh***@petcare.vn'); // hồ sơ online: email của tài khoản
    expect(items[1]).toMatchObject({
      fullName: 'Lê Hoàng Long',
      maskedEmail: 'lo***@gmail.com',
      createdChannel: 'COUNTER',
      hasAccount: false,
      pets: [{ petId: 4, name: 'Lu', species: 'DOG', deceased: false }],
    });
  });

  it('tìm theo họ tên không dấu và theo tên thú', async () => {
    const byName = await client.get('/api/customers', { params: { name: 'hoang long' }, ...(await desk()) });
    expect(ids(byName.data.data.content)).toEqual([2, 3]);
    const byPet = await client.get('/api/customers', { params: { petName: 'mochi' }, ...(await desk()) });
    expect(ids(byPet.data.data.content)).toEqual([1]);
  });

  it('bộ lọc rỗng trả danh sách khách phân trang; khách hàng không tra cứu được', async () => {
    const all = await client.get('/api/customers', await desk());
    expect(all.status).toBe(200);
    expect(ids(all.data.data.content)).toEqual([1, 2, 3, 4]);
    const res = await failure(client.get('/api/customers', { params: { phone: '0905111222' }, ...(await owner()) }));
    expect(res.status).toBe(403);
  });
});

describe('hồ sơ khách tại quầy (UC22)', () => {
  it('SĐT trùng vẫn tạo, trả danh sách nghi trùng và tra cứu được ngay (BR-KH-10)', async () => {
    const res = await client.post('/api/customers', { fullName: 'Trần Văn Nam', phone: '0905111222' }, await desk());
    expect(res.status).toBe(201);
    expect(res.data.data.customer).toMatchObject({ fullName: 'Trần Văn Nam', createdChannel: 'COUNTER', hasAccount: false });
    expect(ids(res.data.data.duplicatePhoneProfiles)).toEqual([2, 3, 4]);

    const found = await client.get('/api/customers', { params: { name: 'tran van nam' }, ...(await desk()) });
    expect(ids(found.data.data.content)).toEqual([res.data.data.customer.customerId]);
  });

  it('thiếu SĐT → 400 theo trường; bác sĩ không được tạo → 403', async () => {
    const missing = await failure(client.post('/api/customers', { fullName: 'Ngô Bảo' }, await desk()));
    expect(missing.data.errorCode).toBe('VALIDATION_FAILED');
    expect(missing.data.message).toContain('phone:');
    const res = await failure(client.post('/api/customers', { fullName: 'Ngô Bảo', phone: '0911000111' }, await vet()));
    expect(res.status).toBe(403);
  });

  it('hồ sơ tại quầy không xóa được SĐT (BR-KH-01); hồ sơ có tài khoản không sửa email ở đây', async () => {
    expect(ruleOf(await failure(client.patch('/api/customers/3', { phone: '' }, await desk())))).toBe('BR-KH-01');
    expect(ruleOf(await failure(client.patch('/api/customers/1', { email: 'moi@petcare.vn' }, await desk())))).toBe('BR-TK-16');
  });

  it('đổi SĐT sang số đã có thì cảnh báo nghi trùng, đổi tên thì không', async () => {
    const phone = await client.patch('/api/customers/1', { phone: '0905111222' }, await desk());
    expect(ids(phone.data.data.duplicatePhoneProfiles)).toEqual([2, 3, 4]);
    const name = await client.patch('/api/customers/1', { fullName: 'Nguyễn Thu Trang' }, await desk());
    expect(name.data.data.duplicatePhoneProfiles).toEqual([]);
  });
});

describe('thú cưng (UC24)', () => {
  it('khách chỉ thấy thú của mình, cân nặng hiện tại là lần đo mới nhất; hồ sơ chờ liên kết bị chặn (BR-TK-19)', async () => {
    const mine = await client.get('/api/me/pets', await owner());
    expect(mine.data.data.map((p: { name: string }) => p.name)).toEqual(['Mochi', 'Bim', 'Tôm']);
    expect(mine.data.data[0].currentWeightKg).toBe(4.2);
    expect((await failure(client.get('/api/pets/4', await owner()))).status).toBe(404);
    expect(ruleOf(await failure(client.get('/api/me/pets', await as('khachmoi@petcare.vn'))))).toBe('BR-TK-19');
  });

  it('trùng tên + loài chỉ cảnh báo (BR-KH-02); ngày sinh ở tương lai → 400', async () => {
    const twin = await client.post('/api/me/pets', { name: 'mochi', species: 'CAT', sex: 'FEMALE' }, await owner());
    expect(twin.status).toBe(201);
    expect(twin.data.data.duplicateNameWarning).toBe(true);
    const otherSpecies = await client.post('/api/me/pets', { name: 'Mochi', species: 'DOG', sex: 'MALE' }, await owner());
    expect(otherSpecies.data.data.duplicateNameWarning).toBe(false);
    const future = await failure(client.post('/api/me/pets', { name: 'Na', species: 'DOG', sex: 'MALE', birthDate: '2999-01-01' }, await owner()));
    expect(future.data.message).toContain('birthDate:');
  });

  it('lễ tân thêm thú cho hồ sơ tại quầy; hồ sơ không có → 404', async () => {
    const res = await client.post('/api/customers/4/pets', { name: 'Miu', species: 'CAT', sex: 'FEMALE' }, await desk());
    expect(res.data.data).toMatchObject({ pet: { customerId: 4, name: 'Miu' }, duplicateNameWarning: true });
    expect((await failure(client.post('/api/customers/999/pets', { name: 'X', species: 'CAT', sex: 'MALE' }, await desk()))).status).toBe(404);
  });

  it('khóa loài khi đã có bệnh án / mũi tiêm (BR-KH-03)', async () => {
    expect(ruleOf(await failure(client.patch('/api/pets/1', { species: 'DOG' }, await owner())))).toBe('BR-KH-03');
    const res = await client.patch('/api/pets/3', { species: 'CAT' }, await owner());
    expect(res.data.data.pet.species).toBe('CAT');
  });

  it('đánh dấu đã mất: phải xác nhận, chặn khi có lượt khám mở, không hoàn tác, sau đó chỉ đọc (BR-KH-05)', async () => {
    const unconfirmed = await failure(client.post('/api/pets/3/mark-deceased', { deceasedOn: '2026-10-01', confirmed: false }, await owner()));
    expect(unconfirmed.data.errorCode).toBe('VALIDATION_FAILED');
    expect(ruleOf(await failure(client.post('/api/pets/4/mark-deceased', { deceasedOn: '2026-10-01', confirmed: true }, await desk())))).toBe('BR-KH-05');

    const res = await client.post('/api/pets/3/mark-deceased', { deceasedOn: '2026-10-01', confirmed: true }, await owner());
    expect(res.data.data).toMatchObject({ deceasedOn: '2026-10-01', deletable: false });
    const again = await failure(client.post('/api/pets/3/mark-deceased', { deceasedOn: '2026-10-01', confirmed: true }, await owner()));
    expect(again.data).toMatchObject({ errorCode: 'INVALID_STATE_TRANSITION', statusCode: 409 });
    expect(ruleOf(await failure(client.patch('/api/pets/3', { name: 'Tôm Tôm' }, await owner())))).toBe('BR-KH-05');
    expect(ruleOf(await failure(client.post('/api/pets/3/weights', { weightKg: 0.2 }, await owner())))).toBe('BR-KH-05');
  });

  it('chỉ xóa được thú chưa phát sinh giao dịch (BR-KH-06)', async () => {
    expect(ruleOf(await failure(client.delete('/api/pets/1', await owner())))).toBe('BR-KH-06');
    expect((await client.delete('/api/pets/3', await owner())).status).toBe(204);
    expect((await failure(client.get('/api/pets/3', await owner()))).status).toBe(404);
  });
});

describe('chuyển chủ (UC26)', () => {
  it('chặn khi chưa xác nhận chủ cũ, cùng chủ, thú đang có việc dở (BR-KH-08) hoặc không phải lễ tân', async () => {
    const unconfirmed = await failure(client.post('/api/pets/2/transfer-owner', { newCustomerId: 4, previousOwnerConfirmed: false }, await desk()));
    expect(unconfirmed.data.errorCode).toBe('VALIDATION_FAILED');
    const sameOwner = await failure(client.post('/api/pets/2/transfer-owner', { newCustomerId: 1, previousOwnerConfirmed: true }, await desk()));
    expect(sameOwner.status).toBe(400);
    expect(ruleOf(await failure(client.post('/api/pets/4/transfer-owner', { newCustomerId: 4, previousOwnerConfirmed: true }, await desk())))).toBe('BR-KH-08');
    expect((await failure(client.post('/api/pets/2/transfer-owner', { newCustomerId: 4, previousOwnerConfirmed: true }, await vet()))).status).toBe(403);
  });

  it('sau khi chuyển: chủ cũ nhận 404, chủ mới có thú, lịch sử tiêm đi theo thú', async () => {
    await client.post('/api/pets/2/transfer-owner', { newCustomerId: 4, previousOwnerConfirmed: true }, await desk());
    expect((await failure(client.get('/api/pets/2', await owner()))).status).toBe(404);
    const detail = await client.get('/api/customers/4', await desk());
    expect(detail.data.data.pets.map((p: { petId: number }) => p.petId)).toContain(2);
    const health = await client.get('/api/pets/2/health-record', await desk());
    expect(health.data.data.vaccinations).toHaveLength(1);
  });
});

describe('cân nặng chủ tự khai (BR-KH-04)', () => {
  it('phải > 0, mới nhất đứng đầu và thành cân nặng hiện tại; nhân viên không dùng endpoint này', async () => {
    expect(ruleOf(await failure(client.post('/api/pets/2/weights', { weightKg: 0 }, await owner())))).toBe('BR-KH-04');
    const added = await client.post('/api/pets/2/weights', { weightKg: 7.1, measuredAt: '2026-10-15T08:00:00+07:00' }, await owner());
    expect(added.data.data).toMatchObject({ weightKg: 7.1, source: 'OWNER' });
    const list = await client.get('/api/pets/2/weights', await owner());
    expect(list.data.data[0].weightKg).toBe(7.1);
    expect((await client.get('/api/pets/2', await owner())).data.data.currentWeightKg).toBe(7.1);
    expect((await failure(client.post('/api/pets/2/weights', { weightKg: 5 }, await desk()))).status).toBe(403);
  });
});

describe('tài khoản của hồ sơ khách tại quầy (UC22, identity-v1 #25–27)', () => {
  const ID = { verificationMethod: 'ID_CARD_IN_PERSON' } as const;

  it('sửa email tài khoản qua OTP gửi tới email mới; sau đó đăng nhập bằng email mới (BR-TK-16)', async () => {
    const sent = await client.post('/api/customers/1/account-email-change', { newEmail: 'trang.moi@gmail.com', ...ID }, await desk());
    expect(sent.data.data.maskedEmail).toBeNull(); // BE #25: maskedEmail luôn null, không che email mới
    expect(sent.data.data.codeLength).toBe(6);
    expect(ruleOf(await failure(client.post('/api/customers/1/account-email-change', { newEmail: 'trang.moi@gmail.com', ...ID }, await desk())))).toBe('BR-TK-07');
    expect(ruleOf(await failure(client.post('/api/customers/1/account-email-change/confirm', { code: '000000' }, await desk())))).toBe('BR-TK-05');
    expect((await client.post('/api/customers/1/account-email-change/confirm', { code: '123456' }, await desk())).status).toBe(204);

    // Khoảng trống BE-2, ADR-0034 TBD: BE chỉ đổi email TÀI KHOẢN, không đồng bộ customers.email của hồ sơ (BE test `customerProfileEmailIsNotSyncedKnownGap`).
    // Khi BE-2 đồng bộ thì đổi ca này theo (và trả `accountEmailOf` về email hiện tại của tài khoản).
    expect((await client.get('/api/customers/1', await desk())).data.data.customer.email).toBe('khach@petcare.vn');
    expect((await client.post('/api/auth/login', { email: 'trang.moi@gmail.com', password: MOCK_PASSWORD })).status).toBe(200);
    expect((await failure(client.post('/api/auth/login', { email: 'khach@petcare.vn', password: MOCK_PASSWORD }))).status).toBe(401);
  });

  it('từ chối: hồ sơ chưa có tài khoản (400 không đuôi BR), email đã dùng, thiếu phương thức xác minh, không phải lễ tân', async () => {
    const unlinked = await failure(client.post('/api/customers/3/account-email-change', { newEmail: 'a@b.vn', ...ID }, await desk()));
    expect([unlinked.status, unlinked.data.errorCode, unlinked.data.message]).toEqual([
      400,
      'VALIDATION_FAILED',
      'Hồ sơ chưa gắn tài khoản online nên không có email tài khoản để sửa',
    ]);
    expect(ruleOf(await failure(client.post('/api/customers/1/account-email-change', { newEmail: 'reception@store1.vn', ...ID }, await desk())))).toBe('BR-TK-01');
    const noMethod = await failure(client.post('/api/customers/1/account-email-change', { newEmail: 'a@b.vn' }, await desk()));
    expect(noMethod.data.message).toBe('verificationMethod: Phương thức xác minh không được để trống');
    expect((await failure(client.post('/api/customers/1/account-email-change', { newEmail: 'a@b.vn', ...ID }, await vet()))).status).toBe(403);
  });

  // Câu báo lỗi chép nguyên văn từ BE (CounterLinkStepService MSG_*, LinkAccountNotFoundException); ca đầy đủ ở identity.mock.test.ts.
  const NO_EMAIL = 'Hồ sơ tại quầy chưa có email. Hãy bổ sung email vào hồ sơ (sửa hồ sơ khách) rồi liên kết lại (BR-TK-19)';
  const HAS_ACCOUNT = 'Hồ sơ này đã gắn tài khoản (hồ sơ online hoặc đã liên kết) (BR-TK-19)';
  const ONLINE_HAS_DATA = 'Hồ sơ online của tài khoản đã có thú cưng, lịch hẹn, đặt chỗ, đơn hàng hoặc góp ý nên không liên kết được (BR-TK-19)';
  const ACCOUNT_NOT_FOUND = 'Không tìm thấy tài khoản khách hàng đã kích hoạt với email này';

  it('liên kết hồ sơ tại quầy với tài khoản online: hồ sơ chưa có email thì được hướng dẫn bổ sung email, rồi hồ sơ online bị xóa, khách thấy thú của hồ sơ tại quầy (BR-TK-19)', async () => {
    // Hồ sơ #4 chưa có email: BE trả hướng dẫn, lễ tân sửa hồ sơ khách rồi liên kết lại.
    const refused = await failure(client.post('/api/customers/4/link-account', { accountEmail: 'khachmoi@petcare.vn', ...ID }, await desk()));
    expect([refused.status, refused.data.errorCode, refused.data.message]).toEqual([400, 'BUSINESS_RULE_VIOLATION', NO_EMAIL]);
    expect((await client.patch('/api/customers/4', { email: 'hoa.le@gmail.com' }, await desk())).status).toBe(200);

    const res = await client.post('/api/customers/4/link-account', { accountEmail: 'khachmoi@petcare.vn', ...ID }, await desk());
    expect(res.data.data).toEqual({ customerId: 4 });
    expect((await client.get('/api/customers/4', await desk())).data.data.customer).toMatchObject({ hasAccount: true, email: 'khachmoi@petcare.vn' });
    const byPhone = await client.get('/api/customers', { params: { phone: '0905111222' }, ...(await desk()) });
    expect(ids(byPhone.data.data.content)).toEqual([3, 4]);
    const pets = await client.get('/api/me/pets', await as('khachmoi@petcare.vn'));
    expect(pets.data.data.map((p: { name: string }) => p.name)).toEqual(['Miu']);
    // Hồ sơ đã liên kết thì không liên kết lần nữa: một câu chung, kể cả khi email tài khoản gõ lạ.
    for (const accountEmail of ['khachmoi@petcare.vn', 'chua-co@gmail.com']) {
      expect((await failure(client.post('/api/customers/4/link-account', { accountEmail, ...ID }, await desk()))).data.message).toBe(HAS_ACCOUNT);
    }
  });

  it('không liên kết: hồ sơ đã gắn tài khoản, tài khoản đã có dữ liệu, email không có tài khoản (404 một câu chung)', async () => {
    expect((await failure(client.post('/api/customers/2/link-account', { accountEmail: 'khachmoi@petcare.vn', ...ID }, await desk()))).data.message).toBe(HAS_ACCOUNT);
    expect((await failure(client.post('/api/customers/3/link-account', { accountEmail: 'khach@petcare.vn', ...ID }, await desk()))).data.message).toBe(ONLINE_HAS_DATA);
    const unknown = await failure(client.post('/api/customers/3/link-account', { accountEmail: 'chua-co@gmail.com', ...ID }, await desk()));
    expect([unknown.status, unknown.data.errorCode, unknown.data.message]).toEqual([404, 'RESOURCE_NOT_FOUND', ACCOUNT_NOT_FOUND]);
  });
});

describe('hồ sơ sức khỏe (UC25)', () => {
  // Hồ sơ thú #1 còn có các lượt thật của mock lâm sàng (T37: lượt 61, 2001) nên tìm lượt mẫu 1002 theo mã, không theo vị trí; ghim ngày để lượt thật không đổi ngày tái khám sắp tới.
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-10-20T10:00:00+07:00'));
  });
  afterEach(() => vi.useRealTimers());
  type HealthVisit = { visitId: number; internalNote?: string; addenda: { addendumId: number }[] };
  const seededVisit = (visits: HealthVisit[]) => visits.find((v) => v.visitId === 1002)!;

  it('khách là chủ nhận đủ mục nhưng không có ghi chú / bản bổ sung nội bộ (BR-KH-07)', async () => {
    const res = await client.get('/api/pets/1/health-record', await owner());
    const latest = seededVisit(res.data.data.visits);
    expect(latest).toMatchObject({ diagnosis: 'Viêm da dị ứng — tái khám', followUpDate: '2026-10-24', serviceGroup: 'MEDICAL' });
    expect(latest).not.toHaveProperty('internalNote');
    expect(latest.addenda.map((a) => a.addendumId)).toEqual([1]);
    expect(res.data.data.upcomingFollowUpDate).toBe('2026-10-24');
  });

  it('nhân viên thấy ghi chú nội bộ; khách không phải chủ nhận 403', async () => {
    const res = await client.get('/api/pets/1/health-record', await vet());
    const latest = seededVisit(res.data.data.visits);
    expect(latest.internalNote).toBeTruthy();
    expect(latest.addenda).toHaveLength(2);
    const other = await failure(client.get('/api/pets/4/health-record', await owner()));
    expect(other.data).toMatchObject({ errorCode: 'ACCESS_DENIED_SCOPE_MISMATCH', statusCode: 403 });
  });
});

describe('#22/#23 dị ứng (BR-KH-15)', () => {
  it('thứ tự lỗi như BE: trùng (VALIDATION_FAILED) đứng trước 403 lễ tân; 403 trước BR-TK-19; BR-TK-19 trước 404; 404 trước BR-KH-05', async () => {
    const dup = await failure(client.put('/api/pets/1/allergies', { allergies: [{ allergen: 'CHICKEN' }, { allergen: 'CHICKEN' }] }, await desk()));
    expect(dup.data).toMatchObject({ statusCode: 400, errorCode: 'VALIDATION_FAILED' });

    expect((await failure(client.put('/api/pets/1/allergies', { allergies: [] }, await desk()))).status).toBe(403);
    expect(ruleOf(await failure(client.put('/api/pets/4/allergies', { allergies: [] }, await as('khachmoi@petcare.vn'))))).toBe('BR-TK-19');
    expect((await failure(client.put('/api/pets/4/allergies', { allergies: [] }, await owner()))).status).toBe(404);

    await client.post('/api/pets/1/mark-deceased', { deceasedOn: '2026-10-10', confirmed: true }, await desk());
    expect(ruleOf(await failure(client.put('/api/pets/1/allergies', { allergies: [{ allergen: 'CHICKEN' }] }, await owner())))).toBe('BR-KH-05');
    expect((await client.get('/api/pets/1/allergies', await owner())).status).toBe(200);
  });

  it('mã lạ FEATHER → MALFORMED_REQUEST; 11 mục / ghi chú 201 ký tự → VALIDATION_FAILED', async () => {
    expect((await failure(client.put('/api/pets/1/allergies', { allergies: [{ allergen: 'FEATHER' }] }, await owner()))).data).toMatchObject({
      statusCode: 400,
      errorCode: 'MALFORMED_REQUEST',
    });
    const eleven = ['CHICKEN', 'BEEF', 'PORK', 'FISH', 'LAMB', 'DAIRY', 'EGG', 'WHEAT', 'CORN', 'SOY', 'SOY'].map((allergen) => ({ allergen }));
    expect((await failure(client.put('/api/pets/1/allergies', { allergies: eleven }, await owner()))).data).toMatchObject({
      statusCode: 400,
      errorCode: 'VALIDATION_FAILED',
    });
    expect((await failure(client.put('/api/pets/1/allergies', { allergies: [{ allergen: 'FISH', note: 'x'.repeat(201) }] }, await owner()))).data).toMatchObject({
      statusCode: 400,
      errorCode: 'VALIDATION_FAILED',
    });
    expect((await failure(client.put('/api/pets/1/allergies', { allergies: [null] }, await owner()))).data).toMatchObject({
      statusCode: 400,
      errorCode: 'VALIDATION_FAILED',
    });
  });

  it('VET và chủ ghi được; lễ tân, chăm sóc 403; GET mở cho cả bốn vai trò', async () => {
    expect((await client.put('/api/pets/1/allergies', { allergies: [{ allergen: 'CHICKEN' }] }, await owner())).status).toBe(200);
    expect((await client.put('/api/pets/1/allergies', { allergies: [{ allergen: 'EGG' }] }, await vet())).status).toBe(200);
    for (const email of ['reception@store1.vn', 'caretaker@store1.vn', 'admin@petcare.vn', 'chuoi@petcare.vn', 'manager@store1.vn']) {
      expect((await failure(client.put('/api/pets/1/allergies', { allergies: [] }, await as(email)))).status).toBe(403);
    }
    for (const auth of [await owner(), await desk(), await vet(), await as('caretaker@store1.vn')]) {
      expect((await client.get('/api/pets/1/allergies', auth)).status).toBe(200);
    }
    for (const email of ['admin@petcare.vn', 'chuoi@petcare.vn', 'manager@store1.vn']) {
      expect((await failure(client.get('/api/pets/1/allergies', await as(email)))).status).toBe(403);
    }
  });

  it('thay cả tập: dòng bỏ đi không còn trong GET và petAllergens; xóa thú bỏ luôn dị ứng', async () => {
    await client.put('/api/pets/3/allergies', { allergies: [{ allergen: 'FISH' }, { allergen: 'CHICKEN', note: 'ngứa' }] }, await owner());
    const first = (await client.get('/api/pets/3/allergies', await owner())).data.data;
    expect(first.map((a: { allergen: string }) => a.allergen)).toEqual(['CHICKEN', 'FISH']);
    expect(petAllergens(3)).toEqual(['CHICKEN', 'FISH']);

    await client.put('/api/pets/3/allergies', { allergies: [{ allergen: 'FISH' }, { allergen: 'BEEF' }] }, await owner());
    const second = (await client.get('/api/pets/3/allergies', await owner())).data.data;
    expect(second.map((a: { allergen: string }) => a.allergen)).toEqual(['BEEF', 'FISH']);
    expect(petAllergens(3)).toEqual(['BEEF', 'FISH']);

    expect((await client.delete('/api/pets/3', await desk())).status).toBe(204);
    expect(petAllergens(3)).toEqual([]);
  });
});
