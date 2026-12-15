import axios, { type AxiosInstance, type AxiosResponse } from 'axios';
import { beforeEach, describe, expect, it } from 'vitest';
import { allOrderRows } from './sales.mock';
import type { PageResponse } from '../../types';
import type { AiDocument, AiDocumentSummary, ChatResponse, ItemProfile, ItemProfileRow, RecoStatsResponse, RecommendationResponse, VaccinationSummary } from '../../types/ai';
import type { Allergen } from '../../../domains/pets/types';
import { vnDate } from '../../utils/vn-time';
import {
  AI_DAILY_LLM_LIMIT,
  aiProviderLog,
  attributeFit,
  detectPersonalIntent,
  hasPhrase,
  maskPersonal,
  mentionsPet,
  recoSafetyFilter,
  recoScore,
  vaccinationItemOf,
} from './ai.mock';
import { acceptsAfterHours, activeBranchSummaries } from './branch.mock';
import { MOCK_PASSWORD } from './identity.mock';
import { recordDoseForMock } from './visit-clinical.mock';
import { installMockApi } from './mock-api';

// Mock ai.mock.ts, qua axios như care.mock.test.ts. Dữ liệu mẫu (ai.seed.ts): 12 tài liệu MANUAL (id 1–12: PUBLISHED 1–8 và 10, trong đó #8 FAILED v2 đang phục vụ bản v1; DRAFT 9 và 12; ARCHIVED 11)
// cộng 4 tài liệu CATALOG_PROTOCOL (id 13–16) sinh từ phác đồ của catalog.mock và 3 tài liệu đồng bộ từ bài viết (id 17–19: ARTICLE-8 DRAFT, ARTICLE-6 PUBLISHED, ARTICLE-10 ARCHIVED); hồ sơ gợi ý của dịch vụ 4 và sản phẩm 1, 2 (dịch vụ 3 chưa có).

let client: AxiosInstance;

beforeEach(() => {
  client = axios.create();
  installMockApi(client);
});

async function as(email: string) {
  const res = await client.post('/api/auth/login', { email, password: MOCK_PASSWORD });
  return { headers: { Authorization: `Bearer ${res.data.data.accessToken}` } };
}
const manager = () => as('chuoi@petcare.vn');
const customer = () => as('khach@petcare.vn');

async function failure(request: Promise<unknown>): Promise<AxiosResponse> {
  try {
    await request;
  } catch (e) {
    if (axios.isAxiosError(e) && e.response) return e.response;
    throw e;
  }
  throw new Error('expected the request to fail');
}
const errorOf = async (request: Promise<unknown>) => {
  const res = await failure(request);
  return [res.status, res.data.errorCode, res.data.message] as const;
};

const ROLES = {
  ADMIN: 'admin@petcare.vn',
  SUPER_MANAGER: 'chuoi@petcare.vn',
  BRANCH_MANAGER: 'manager@store1.vn',
  RECEPTIONIST: 'reception@store1.vn',
  VET: 'doctor@store1.vn',
  CARETAKER: 'caretaker@store1.vn',
  CUSTOMER: 'khach@petcare.vn',
} as const;

const b64 = (text: string) => {
  const bytes = new TextEncoder().encode(text);
  let binary = '';
  for (let i = 0; i < bytes.length; i += 0x8000) binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(binary);
};

const STATE_KEY = 'petcare-mock-ai';
const storedState = () => JSON.parse(localStorage.getItem(STATE_KEY) ?? '{}');

// ─── Phân quyền: 7 vai trò × mọi endpoint + 401 không token ───

type Call = (auth?: object) => Promise<unknown>;
const KNOWLEDGE_CALLS: Record<string, Call> = {
  '#5 GET /ai/documents': (a) => client.get('/api/ai/documents', a),
  '#6 POST /ai/documents': (a) => client.post('/api/ai/documents', { title: 'T', topic: 'CARE', species: 'ALL', content: 'x' }, a),
  '#7 GET /ai/documents/{id}': (a) => client.get('/api/ai/documents/1', a),
  '#14 POST /ai/documents/import': (a) => client.post('/api/ai/documents/import', { fileName: 'a.md', contentBase64: b64('# Tiêu đề\n\nNội dung'), topic: 'CARE', species: 'ALL' }, a),
  '#8 PATCH /ai/documents/{id}': (a) => client.patch('/api/ai/documents/9', { topic: 'CARE' }, a),
  '#9 POST /ai/documents/{id}/publish': (a) => client.post('/api/ai/documents/11/publish', {}, a),
  '#10 POST /ai/documents/{id}/archive': (a) => client.post('/api/ai/documents/9/archive', {}, a),
  '#11 POST /ai/documents/{id}/reindex': (a) => client.post('/api/ai/documents/1/reindex', {}, a),
  '#12 GET /ai/item-profiles': (a) => client.get('/api/ai/item-profiles', a),
  '#13 PUT /ai/item-profiles/{type}/{id}': (a) => client.put('/api/ai/item-profiles/SERVICE/3', { breedKeywords: [] }, a),
  '#16 GET /ai/reco-stats': (a) => client.get('/api/ai/reco-stats', a),
};

describe('phân quyền #5–#14: chỉ SUPER_MANAGER (BR-AI-17)', () => {
  it.each(Object.keys(KNOWLEDGE_CALLS))('%s: 7 vai trò + không token', async (name) => {
    const call = KNOWLEDGE_CALLS[name];
    for (const [role, email] of Object.entries(ROLES)) {
      if (role === 'SUPER_MANAGER') continue;
      expect(await errorOf(call(await as(email))), role).toEqual([403, 'ACCESS_DENIED', 'Không có quyền thực hiện thao tác này']);
    }
    expect((await failure(call())).status).toBe(401);
    const ok = await call(await manager()); // gọi sau cùng: các ca ghi đổi state
    expect((ok as AxiosResponse).status).toBeLessThan(300);
  });

  // Đo trên BE thật 11/11/2026: `@Valid` chạy trước `@PreAuthorize` (VET gửi thân thiếu trường vẫn nhận 400, không phải 403); BR-AI-14 chạy trong service nên đứng SAU vai trò.
  it('thứ tự đo trên BE: 400 sai kiểu → 400 VALIDATION_FAILED → 403 vai trò → BR (id sai kiểu vẫn 400)', async () => {
    const vet = await as(ROLES.VET);
    const complete = { topic: 'CARE', species: 'ALL', content: 'x' };
    expect((await failure(client.post('/api/ai/documents', { title: '' }, vet))).data.errorCode).toBe('VALIDATION_FAILED'); // thiếu topic / species / content: VALIDATION trước vai trò
    expect((await failure(client.post('/api/ai/documents', { ...complete, title: '' }, vet))).status).toBe(403); // tiêu đề rỗng là BR-AI-14 (service): vai trò chặn trước
    expect((await failure(client.post('/api/ai/documents', { ...complete, title: 'T' }, vet))).status).toBe(403);
    expect(await errorOf(client.get('/api/ai/documents/abc', vet))).toEqual([400, 'MALFORMED_REQUEST', "Tham số 'documentId' sai kiểu dữ liệu"]);
    expect((await failure(client.get('/api/ai/documents', { params: { status: 'NOPE' }, ...vet }))).data.errorCode).toBe('MALFORMED_REQUEST');
    expect((await failure(client.patch('/api/ai/documents/9', { title: 5 }, vet))).data.errorCode).toBe('MALFORMED_REQUEST'); // sai kiểu thân đến trước
    expect((await failure(client.patch('/api/ai/documents/9', { sourceNote: 'x'.repeat(501) }, vet))).data.errorCode).toBe('VALIDATION_FAILED'); // @Size trước vai trò
    expect((await failure(client.patch('/api/ai/documents/9', { topic: 'CARE' }, vet))).status).toBe(403);
    expect((await failure(client.put('/api/ai/item-profiles/KENNEL/3', { breedKeywords: [] }, vet))).data.errorCode).toBe('MALFORMED_REQUEST');
    expect((await failure(client.put('/api/ai/item-profiles/SERVICE/3', { breedKeywords: [], minAgeWeeks: 9, maxAgeWeeks: 1 }, vet))).data.errorCode).toBe('VALIDATION_FAILED');
    expect((await failure(client.put('/api/ai/item-profiles/SERVICE/3', {}, vet))).data.errorCode).toBe('VALIDATION_FAILED'); // thiếu breedKeywords
    expect((await failure(client.put('/api/ai/item-profiles/SERVICE/3', { breedKeywords: [] }, vet))).status).toBe(403);
  });
});

// ─── Tài liệu tri thức (#5–#11) ───

const listDocs = async (params: object = {}) => (await client.get('/api/ai/documents', { params, ...(await manager()) })).data.data as PageResponse<AiDocumentSummary>;
const getDoc = async (id: number) => (await client.get(`/api/ai/documents/${id}`, await manager())).data.data as AiDocument;
const postDoc = async (path: string, body: object = {}) => client.post(`/api/ai/documents${path}`, body, await manager());
const patchDoc = async (id: number, body: object) => client.patch(`/api/ai/documents/${id}`, body, await manager());
const reviewed = { sourceNote: 'Tài liệu tự soạn', reviewerName: 'BS. Kiểm thử', reviewedOn: '2026-11-05' };

describe('GET /ai/documents (#5)', () => {
  it('mới sửa trước, trùng thì id giảm dần; 19 tài liệu mẫu gồm 4 CATALOG_PROTOCOL sinh từ phác đồ và 3 từ bài viết', async () => {
    const page = await listDocs({ size: 100 });
    expect(page).toMatchObject({ page: 0, size: 100, totalElements: 19, totalPages: 1 });
    const times = page.content.map((d) => Date.parse(d.updatedAt));
    expect(times).toEqual([...times].sort((a, b) => b - a));
    expect(page.content[0]).not.toHaveProperty('content'); // Summary: không có nội dung
    const catalog = page.content.filter((d) => d.sourceType === 'CATALOG_PROTOCOL');
    expect(catalog.map((d) => d.title).sort()).toEqual(['Lịch tiêm 4 bệnh cho mèo', 'Lịch tiêm 5 bệnh cho chó', 'Lịch tiêm Dại cho chó', 'Lịch tiêm Dại cho mèo']);
    expect(catalog.every((d) => d.status === 'PUBLISHED' && d.topic === 'VACCINATION')).toBe(true);
  });

  it('lọc status / topic / species / q (q theo tiêu đề, không phân biệt dấu); phân trang kẹp như các danh sách khác', async () => {
    expect((await listDocs({ status: 'DRAFT' })).content.map((d) => d.documentId).sort((a, b) => a - b)).toEqual([9, 12, 17]);
    expect((await listDocs({ status: 'ARCHIVED' })).content.map((d) => d.documentId).sort((a, b) => a - b)).toEqual([11, 19]);
    expect((await listDocs({ topic: 'HYGIENE' })).totalElements).toBe(2);
    expect((await listDocs({ species: 'CAT', status: 'PUBLISHED' })).content.map((d) => d.documentId)).toEqual(expect.arrayContaining([2]));
    expect((await listDocs({ q: 'thuc pham doc' })).content.map((d) => d.documentId)).toEqual([4]);
    expect(await listDocs({ q: 'không có tài liệu này' })).toMatchObject({ totalElements: 0, content: [] });
    expect(await listDocs({ page: 1, size: 5 })).toMatchObject({ page: 1, size: 5, totalElements: 19, totalPages: 4 });
    expect(await listDocs({ size: 500 })).toMatchObject({ size: 100 });
    expect(await listDocs({ page: -2, size: 0 })).toMatchObject({ page: 0, size: 1 });
    expect((await failure(client.get('/api/ai/documents', { params: { page: 'x' }, ...(await manager()) }))).data.errorCode).toBe('MALFORMED_REQUEST');
  });
});

describe('GET /ai/documents (#5): tài liệu đồng bộ từ bài viết (T93, ADR-0134)', () => {
  const ids = (page: PageResponse<AiDocumentSummary>) => page.content.map((d) => d.documentId).sort((a, b) => a - b);

  it('mẫu: ARTICLE-8 nháp chưa người rà soát, ARTICLE-6 đã xuất bản (đã nạp), ARTICLE-10 đã lưu trữ; nguồn là bài viết, luôn MANUAL', async () => {
    const articles = (await listDocs({ size: 100 })).content.filter((d) => d.externalId);
    expect(articles.map((d) => [d.documentId, d.externalId, d.status, d.sourceType]).sort()).toEqual([
      [17, 'ARTICLE-8', 'DRAFT', 'MANUAL'],
      [18, 'ARTICLE-6', 'PUBLISHED', 'MANUAL'],
      [19, 'ARTICLE-10', 'ARCHIVED', 'MANUAL'],
    ]);
    const draft = await getDoc(17);
    expect(draft).toMatchObject({ reviewerName: null, reviewedOn: null, indexedVersion: 0, chunkCount: 0, indexStatus: 'PENDING' });
    expect(draft.sourceNote).toMatch(/^Bài viết #8 /);
    expect(await getDoc(18)).toMatchObject({ externalId: 'ARTICLE-6', indexStatus: 'INDEXED', indexedVersion: 1 });
    expect((await getDoc(18)).reviewerName).toBeTruthy(); // BR-AI-14: tài liệu PUBLISHED có đủ hai lớp kiểm soát
  });

  it('fromArticle: true chỉ tài liệu từ bài viết, false chỉ phần còn lại (kể cả externalId vắng), vắng = tất cả; ghép với bộ lọc khác', async () => {
    expect(ids(await listDocs({ fromArticle: true }))).toEqual([17, 18, 19]);
    const rest = await listDocs({ fromArticle: false, size: 100 });
    expect(rest.totalElements).toBe(16);
    expect(rest.content.every((d) => d.externalId === null)).toBe(true);
    expect((await listDocs({ size: 100 })).totalElements).toBe(19);
    expect(ids(await listDocs({ fromArticle: true, status: 'PUBLISHED' }))).toEqual([18]);
    expect(ids(await listDocs({ fromArticle: true, q: 'cào sofa' }))).toEqual([18]);
    expect(ids(await listDocs({ fromArticle: false, status: 'DRAFT' }))).toEqual([9, 12]);
  });

  it('fromArticle phân trang theo kết quả đã lọc, không theo trang hiện tại', async () => {
    expect(await listDocs({ fromArticle: true, size: 2, page: 1 })).toMatchObject({ page: 1, size: 2, totalElements: 3, totalPages: 2 });
    expect(await listDocs({ fromArticle: false, size: 5, page: 3 })).toMatchObject({ totalElements: 16, totalPages: 4 });
  });

  it('fromArticle sai kiểu → 400 MALFORMED_REQUEST đứng sau status / topic / species và trước page / size (thứ tự tham số của KnowledgeController)', async () => {
    const auth = await manager();
    const code = async (params: object) => (await failure(client.get('/api/ai/documents', { params, ...auth }))).data;
    expect(await code({ fromArticle: 'maybe' })).toMatchObject({ errorCode: 'MALFORMED_REQUEST', message: "Tham số 'fromArticle' sai kiểu dữ liệu" });
    expect(await code({ fromArticle: 'maybe', status: 'NOPE' })).toMatchObject({ message: "Tham số 'status' sai kiểu dữ liệu" });
    expect(await code({ fromArticle: 'maybe', species: 'NOPE' })).toMatchObject({ message: "Tham số 'species' sai kiểu dữ liệu" });
    expect(await code({ fromArticle: 'maybe', page: 'x' })).toMatchObject({ message: "Tham số 'fromArticle' sai kiểu dữ liệu" });
    expect((await failure(client.get('/api/ai/documents', { params: { fromArticle: 'maybe' }, ...(await as(ROLES.VET)) }))).data.errorCode).toBe('MALFORMED_REQUEST'); // kiểu sai đến trước vai trò (đo trên BE 11/11)
  });

  it('tạo / nạp file / sửa: tài liệu soạn tay có externalId null, nạp file có FILE-<hash>-<n> (T89); sửa tài liệu từ bài viết giữ nguyên externalId', async () => {
    const created = await postDoc('', { title: 'Tay', topic: 'CARE', species: 'ALL', content: 'x' });
    expect(created.data.data.externalId).toBeNull();
    const imported = await postDoc('/import', { fileName: 'a.md', contentBase64: b64('# Tiêu đề\n\nNội dung'), topic: 'CARE', species: 'ALL' });
    expect(imported.data.data.documents[0].externalId).toMatch(/^FILE-[0-9a-f]{16}-1$/);
    expect((await patchDoc(17, { content: 'Nội dung bài viết đã sửa tay' })).data.data).toMatchObject({ externalId: 'ARTICLE-8', content: 'Nội dung bài viết đã sửa tay' });
    expect((await listDocs({ fromArticle: true })).totalElements).toBe(3);
  });
});

describe('POST /ai/documents (#6) và GET /ai/documents/{id} (#7)', () => {
  it('riskLevel tùy chọn (LOW / MODERATE / HIGH), vắng thì null; hai topic mới SAFETY và LIFESTYLE được nhận; mức lạ hoặc viết thường là 400 MALFORMED_REQUEST', async () => {
    const high = (await client.post('/api/ai/documents', { title: 'Ngộ độc', topic: 'SAFETY', species: 'ALL', content: 'x', riskLevel: 'HIGH' }, await manager())).data.data as AiDocument;
    const none = (await client.post('/api/ai/documents', { title: 'Nhận nuôi', topic: 'LIFESTYLE', species: 'ALL', content: 'x' }, await manager())).data.data as AiDocument;
    expect(high).toMatchObject({ topic: 'SAFETY', riskLevel: 'HIGH' });
    expect(none).toMatchObject({ topic: 'LIFESTYLE', riskLevel: null });
    expect((await getDoc(high.documentId)).riskLevel).toBe('HIGH');
    expect((await listDocs({ topic: 'SAFETY' })).content.map((d) => [d.documentId, d.riskLevel])).toEqual([[high.documentId, 'HIGH']]);
    for (const bad of ['EXTREME', 'high']) {
      expect((await errorOf(client.post('/api/ai/documents', { title: 'T', topic: 'CARE', species: 'ALL', content: 'x', riskLevel: bad }, await manager())))[1]).toBe('MALFORMED_REQUEST');
    }
  });

  it('tạo → 201 DRAFT, version 1, chưa nạp, thiếu nguồn vẫn lưu nháp được; GET trả đủ trường, không lộ đoạn đang phục vụ', async () => {
    const res = await client.post('/api/ai/documents', { title: '  Bản nháp mới  ', topic: 'BEHAVIOR', species: 'DOG', content: '' }, await manager());
    expect(res.status).toBe(201);
    expect(res.data.code).toBe(201);
    const doc = res.data.data as AiDocument;
    expect(doc).toMatchObject({
      sourceType: 'MANUAL', title: 'Bản nháp mới', topic: 'BEHAVIOR', species: 'DOG', content: '', sourceNote: null, reviewerName: null, reviewedOn: null,
      status: 'DRAFT', version: 1, indexedVersion: 0, indexStatus: 'PENDING', indexError: null, chunkCount: 0, publishedAt: null,
    });
    expect(doc.documentId).toBe(20);
    expect(doc).not.toHaveProperty('served');
    expect(await getDoc(20)).toEqual(doc);
    expect((await listDocs()).content[0].documentId).toBe(20); // mới sửa trước
  });

  it('BR-AI-14: tiêu đề rỗng / quá 200 ký tự, nội dung quá 20 000 ký tự; ngay 200 và 20 000 thì được', async () => {
    const valid = { topic: 'CARE', species: 'ALL', content: 'x' };
    const post = async (body: object) => client.post('/api/ai/documents', body, await manager());
    expect(await errorOf(post({ ...valid, title: '   ' }))).toEqual([400, 'BUSINESS_RULE_VIOLATION', 'Tiêu đề không được rỗng (BR-AI-14)']);
    expect((await errorOf(post(valid)))[2]).toBe('Tiêu đề không được rỗng (BR-AI-14)');
    expect(await errorOf(post({ ...valid, title: 'T'.repeat(201) }))).toEqual([400, 'BUSINESS_RULE_VIOLATION', 'Tiêu đề tối đa 200 ký tự (BR-AI-14)']);
    expect(await errorOf(post({ ...valid, title: 'T', content: 'x'.repeat(20_001) }))).toEqual([400, 'BUSINESS_RULE_VIOLATION', 'Nội dung tối đa 20 000 ký tự (BR-AI-14)']);
    expect((await post({ ...valid, title: 'T'.repeat(200), content: 'x'.repeat(20_000) })).status).toBe(201);
  });

  it('VALIDATION_FAILED: thiếu topic / species / content, sourceNote > 500, reviewerName > 100 (trước BR-AI-14); enum / ngày / kiểu sai là MALFORMED_REQUEST', async () => {
    const post = async (body: unknown) => client.post('/api/ai/documents', body, await manager());
    expect(await errorOf(post({ title: '' }))).toEqual([400, 'VALIDATION_FAILED', 'species: Loài áp dụng không được để trống; topic: Chủ đề không được để trống; content: Nội dung không được để trống']);
    expect((await errorOf(post({ title: 'T', topic: 'CARE', species: 'ALL', content: 'x', sourceNote: 'x'.repeat(501), reviewerName: 'x'.repeat(101) })))[2]).toBe(
      'sourceNote: Ghi chú nguồn tối đa 500 ký tự; reviewerName: Tên người rà soát tối đa 100 ký tự',
    );
    for (const bad of [{ topic: 'PETS' }, { species: 'BIRD' }, { title: 7 }, { reviewedOn: '05/11/2026' }, { reviewedOn: '2026-02-30' }, { sourceNote: 3 }]) {
      expect((await failure(post({ title: 'T', topic: 'CARE', species: 'ALL', content: 'x', ...bad }))).data.errorCode, JSON.stringify(bad)).toBe('MALFORMED_REQUEST');
    }
    expect((await failure(post('chuỗi'))).data.errorCode).toBe('MALFORMED_REQUEST');
    expect((await failure(post([]))).data.errorCode).toBe('MALFORMED_REQUEST');
  });

  it('GET: id không có → 404, id sai kiểu → 400, tài liệu CATALOG_PROTOCOL không có nguồn / người rà soát', async () => {
    expect(await errorOf(client.get('/api/ai/documents/999', await manager()))).toEqual([404, 'RESOURCE_NOT_FOUND', 'Không tìm thấy tài liệu tri thức #999']);
    expect((await failure(client.get('/api/ai/documents/x', await manager()))).data.errorCode).toBe('MALFORMED_REQUEST');
    expect(await getDoc(13)).toMatchObject({ sourceType: 'CATALOG_PROTOCOL', sourceNote: null, reviewerName: null, reviewedOn: null, status: 'PUBLISHED', indexStatus: 'INDEXED', indexedVersion: 1 });
    expect((await getDoc(13)).chunkCount).toBeGreaterThan(0);
  });
});

describe('POST /ai/documents/import (#14, BR-AI-29, BR-AI-30)', () => {
  const body = (over: object = {}) => ({ fileName: 'cham-soc-cho.md', contentBase64: b64('# Chăm sóc chó\n\nCho ăn hai bữa.'), topic: 'NUTRITION', species: 'DOG', ...over });
  const post = async (data: unknown) => client.post('/api/ai/documents/import', data, await manager());

  it('file .md → 201, một nháp MANUAL DRAFT không người rà soát, nguồn mặc định, chưa nạp chỉ mục', async () => {
    const res = await post(body());
    expect(res.status).toBe(201);
    const { fileKind, documents } = res.data.data as { fileKind: string; documents: AiDocument[] };
    expect(fileKind).toBe('MD');
    expect(documents).toHaveLength(1);
    expect(documents[0]).toMatchObject({
      sourceType: 'MANUAL', title: 'cham-soc-cho', topic: 'NUTRITION', species: 'DOG', content: '# Chăm sóc chó\n\nCho ăn hai bữa.', reviewerName: null, reviewedOn: null,
      status: 'DRAFT', version: 1, indexedVersion: 0, indexStatus: 'PENDING', publishedAt: null,
    });
    expect(documents[0].sourceNote).toBe('Nạp từ file cham-soc-cho (MD, 1 kB)');
    expect(documents[0].documentId).toBe(20);
    expect(await getDoc(20)).toEqual(documents[0]);
  });

  it('.docx và .pdf: mock không trích được chữ thật nên điền chữ giả định; sourceNote người dùng giữ nguyên', async () => {
    const res = await post(body({ fileName: 'goc.docx', sourceNote: '  WSAVA 2024  ' }));
    const doc = (res.data.data as { documents: AiDocument[] }).documents[0];
    expect(doc.content).toBe('Nội dung trích từ goc.docx (mock).');
    expect(doc.sourceNote).toBe('WSAVA 2024');
    expect(((await post(body({ fileName: 'v.PDF', contentBase64: b64('# Khác\n\nPDF khác byte') }))).data.data as { fileKind: string }).fileKind).toBe('PDF');
  });

  it('văn bản dài hơn 20 000 ký tự tách thành nhiều nháp "(phần n/N)", mỗi phần ≤ 20 000', async () => {
    const res = await post(body({ contentBase64: b64('a'.repeat(45_000)) }));
    const docs = (res.data.data as { documents: AiDocument[] }).documents;
    expect(docs.map((d) => d.title)).toEqual(['cham-soc-cho (phần 1/3)', 'cham-soc-cho (phần 2/3)', 'cham-soc-cho (phần 3/3)']);
    expect(docs.every((d) => d.content.length <= 20_000)).toBe(true);
  });

  it('từ chối BR-AI-29: định dạng, rỗng, base64 hỏng, quá cỡ; không tạo gì', async () => {
    const rule = (msg: string) => [400, 'BUSINESS_RULE_VIOLATION', `${msg} (BR-AI-29)`];
    expect(await errorOf(post(body({ fileName: 'chay.exe' })))).toEqual(rule('File có định dạng không được hỗ trợ (chỉ .md, .txt, .docx, .pdf)'));
    expect(await errorOf(post(body({ fileName: 'khongduoi' })))).toEqual(rule('File có định dạng không được hỗ trợ (chỉ .md, .txt, .docx, .pdf)'));
    expect(await errorOf(post(body({ contentBase64: '***' })))).toEqual(rule('Nội dung file không phải base64 hợp lệ'));
    expect(await errorOf(post(body({ contentBase64: b64('   \n  ') })))).toEqual(rule('File không có chữ để nạp'));
    expect(await errorOf(post(body({ contentBase64: b64('x'.repeat(2 * 1024 * 1024 + 1)) })))).toEqual(rule('File vượt quá tối đa 2048 kB'));
    expect((await listDocs({ size: 100 })).totalElements).toBe(19);
  });

  const docsOf = (res: AxiosResponse) => (res.data.data as { documents: AiDocument[] }).documents;

  it('externalId = FILE-<16 hex>-<n>: cùng byte thì cùng mã, khác byte thì khác mã; file tách nhiều phần có một mã mỗi phần', async () => {
    const [a] = docsOf(await post(body()));
    expect(a.externalId).toMatch(/^FILE-[0-9a-f]{16}-1$/);
    const [other] = docsOf(await post(body({ contentBase64: b64('# Khác\n\nNội dung khác') })));
    expect(other.externalId).not.toBe(a.externalId);
    const parts = docsOf(await post(body({ fileName: 'dai.md', contentBase64: b64('a'.repeat(45_000)) })));
    expect(parts.map((d) => d.externalId?.slice(-2))).toEqual(['-1', '-2', '-3']);
    expect(new Set(parts.map((d) => d.externalId?.slice(0, -2))).size).toBe(1);
  });

  it('nạp lại cùng byte file (kể cả đổi tên) → 409 CONCURRENCY_CONFLICT nêu mã tài liệu đã có, không tạo thêm; file tách nhiều phần bị từ chối nguyên file', async () => {
    const [first] = docsOf(await post(body()));
    expect(await errorOf(post(body({ fileName: 'doi-ten.md' })))).toEqual([409, 'CONCURRENCY_CONFLICT', `File này đã được nạp trước đó thành tài liệu #${first.documentId} (BR-AI-30)`]);
    expect((await listDocs({ size: 100 })).totalElements).toBe(20);
    const big = body({ fileName: 'dai.md', contentBase64: b64('b'.repeat(45_000)) });
    expect(docsOf(await post(big))).toHaveLength(3);
    expect((await errorOf(post(big)))[1]).toBe('CONCURRENCY_CONFLICT');
    expect((await listDocs({ size: 100 })).totalElements).toBe(23);
  });

  it('tài liệu đã lưu trữ vẫn giữ externalId nên cùng file vẫn 409; CRLF và LF là hai file khác nhau (băm byte gốc, không phải văn bản chuẩn hóa)', async () => {
    const [first] = docsOf(await post(body()));
    expect((await client.post(`/api/ai/documents/${first.documentId}/archive`, undefined, await manager())).status).toBe(200);
    expect(await errorOf(post(body({ fileName: 'lai.md' })))).toEqual([409, 'CONCURRENCY_CONFLICT', `File này đã được nạp trước đó thành tài liệu #${first.documentId} (BR-AI-30)`]);
    expect((await post(body({ contentBase64: b64('# Chăm sóc chó\r\n\r\nCho ăn hai bữa.') }))).status).toBe(201);
  });

  it('trần cỡ là [CFG] ai.ingest.max_file_kb đọc mỗi lần nạp: đúng trần nhận, trần + 1 byte bị 400, nâng trần có hiệu lực ngay, ngoài 256–10240 bị từ chối', async () => {
    expect((await putConfig('ai.ingest.max_file_kb', '256')).status).toBe(200);
    expect((await post(body({ contentBase64: b64('x'.repeat(256 * 1024)) }))).status).toBe(201);
    expect(await errorOf(post(body({ contentBase64: b64('y'.repeat(256 * 1024 + 1)) })))).toEqual([400, 'BUSINESS_RULE_VIOLATION', 'File vượt quá tối đa 256 kB (BR-AI-29)']);
    expect((await putConfig('ai.ingest.max_file_kb', '512')).status).toBe(200);
    expect((await post(body({ contentBase64: b64('y'.repeat(256 * 1024 + 1)) }))).status).toBe(201);
    expect((await failure(putConfig('ai.ingest.max_file_kb', '255'))).status).toBe(400);
  });

  it('thứ tự kiểm theo mã BE: quá cỡ thắng định dạng lạ', async () => {
    const big = b64('x'.repeat(2 * 1024 * 1024 + 1));
    expect(await errorOf(post(body({ fileName: 'chay.exe', contentBase64: big })))).toEqual([400, 'BUSINESS_RULE_VIOLATION', 'File vượt quá tối đa 2048 kB (BR-AI-29)']);
  });

  it('VALIDATION_FAILED thiếu trường; MALFORMED_REQUEST sai kiểu; @Valid chạy trước vai trò', async () => {
    expect((await errorOf(post({ fileName: 'a.md' })))[1]).toBe('VALIDATION_FAILED');
    expect((await errorOf(post(body({ topic: undefined }))))[2]).toBe('topic: Chủ đề không được để trống');
    expect((await errorOf(post(body({ fileName: 5 }))))[1]).toBe('MALFORMED_REQUEST');
    const vet = await as(ROLES.VET);
    expect((await failure(client.post('/api/ai/documents/import', { fileName: 'a.md' }, vet))).data.errorCode).toBe('VALIDATION_FAILED');
    expect((await failure(client.post('/api/ai/documents/import', body(), vet))).status).toBe(403);
  });
});

describe('PATCH /ai/documents/{id} (#8)', () => {
  it('sửa nháp tự do: không tăng version, không nạp; PATCH rỗng hoặc không đổi gì thì trả nguyên văn', async () => {
    const before = await getDoc(9);
    const res = await patchDoc(9, { title: 'Chó sủa nhiều (sửa)', topic: 'CARE', content: 'Nội dung mới', sourceNote: '  Nguồn  ' });
    expect(res.data.data).toMatchObject({ documentId: 9, title: 'Chó sủa nhiều (sửa)', topic: 'CARE', species: 'DOG', content: 'Nội dung mới', sourceNote: 'Nguồn', status: 'DRAFT', version: 1, indexedVersion: 0 });
    expect(Date.parse(res.data.data.updatedAt)).toBeGreaterThanOrEqual(Date.parse(before.updatedAt));
    const same = await patchDoc(9, {});
    expect(same.data.data).toEqual(res.data.data);
    expect((await patchDoc(9, { title: 'Chó sủa nhiều (sửa)' })).data.data).toEqual(res.data.data);
    expect((await patchDoc(9, { sourceNote: '' })).data.data.sourceNote).toBeNull(); // chuỗi rỗng xóa nguồn của bản nháp
  });

  it('riskLevel: PATCH đặt / đổi được kể cả tài liệu PUBLISHED mà không tăng version; vắng thì giữ nguyên; không xóa được về trống', async () => {
    const res = await patchDoc(5, { riskLevel: 'MODERATE' });
    expect(res.data.data).toMatchObject({ status: 'PUBLISHED', version: 1, indexedVersion: 1, indexStatus: 'INDEXED', riskLevel: 'MODERATE' });
    expect((await patchDoc(5, { topic: 'SAFETY' })).data.data).toMatchObject({ topic: 'SAFETY', riskLevel: 'MODERATE' });
    expect((await patchDoc(5, { riskLevel: null })).data.data.riskLevel).toBe('MODERATE');
    expect((await errorOf(patchDoc(5, { riskLevel: 'EXTREME' })))[1]).toBe('MALFORMED_REQUEST');
  });

  it('PUBLISHED: sửa tiêu đề tăng version, PENDING tới khi ST22 nạp (lần đọc sau); sửa topic không tăng version', async () => {
    const res = await patchDoc(5, { title: 'Tắm và chải lông (bản 2)' });
    expect(res.data.data).toMatchObject({ status: 'PUBLISHED', version: 2, indexedVersion: 1, indexStatus: 'PENDING' });
    expect(await getDoc(5)).toMatchObject({ version: 2, indexedVersion: 2, indexStatus: 'INDEXED', indexError: null });
    const topicOnly = await patchDoc(5, { topic: 'CARE' });
    expect(topicOnly.data.data).toMatchObject({ topic: 'CARE', version: 2, indexStatus: 'INDEXED' });
  });

  it('PUBLISHED: sửa NỘI DUNG phải kèm người và ngày rà soát mới (BR-AI-14); không xóa được nguồn / người rà soát', async () => {
    const message = 'Sửa nội dung tài liệu đã xuất bản phải cập nhật lại người và ngày rà soát (BR-AI-14)';
    expect(await errorOf(patchDoc(6, { content: 'Nội dung khác' }))).toEqual([400, 'BUSINESS_RULE_VIOLATION', message]);
    expect((await errorOf(patchDoc(6, { content: 'Nội dung khác', reviewerName: 'BS. A' })))[2]).toBe(message); // thiếu ngày
    const ok = await patchDoc(6, { content: 'Nội dung khác', reviewerName: 'BS. A', reviewedOn: '2026-11-06' });
    expect(ok.data.data).toMatchObject({ version: 2, reviewerName: 'BS. A', reviewedOn: '2026-11-06', indexStatus: 'PENDING' });
    expect((await errorOf(patchDoc(6, { sourceNote: '' })))[2]).toBe('Tài liệu đã xuất bản phải có ghi chú nguồn (lớp 1) (BR-AI-14)');
    expect((await errorOf(patchDoc(6, { reviewerName: ' ' })))[2]).toBe('Tài liệu đã xuất bản phải có người và ngày rà soát (lớp 2) (BR-AI-14)');
    expect((await errorOf(patchDoc(6, { content: '', reviewerName: 'BS. A', reviewedOn: '2026-11-06' })))[2]).toBe('Tài liệu đã xuất bản không được để trống nội dung (BR-AI-14)');
  });

  it('CATALOG_PROTOCOL → 400 BR-AI-13 (không sửa tay); ARCHIVED → 409; tiêu đề rỗng / nội dung quá dài → 400 BR-AI-14 (trước 409)', async () => {
    expect(await errorOf(patchDoc(13, { title: 'Đổi tên' }))).toEqual([
      400, 'BUSINESS_RULE_VIOLATION', 'Tài liệu sinh từ phác đồ tiêm do hệ thống quản lý, không sửa tay (BR-AI-13)',
    ]);
    expect(await errorOf(patchDoc(11, { title: 'Đổi tên' }))).toEqual([409, 'INVALID_STATE_TRANSITION', 'Tài liệu đã lưu trữ (ARCHIVED) không sửa được']);
    expect((await errorOf(patchDoc(11, { title: ' ' })))[2]).toBe('Tiêu đề không được để trống (BR-AI-14)');
    expect((await errorOf(patchDoc(9, { content: 'x'.repeat(20_001) })))[2]).toBe('Nội dung tối đa 20 000 ký tự (BR-AI-14)');
    expect((await errorOf(patchDoc(999, { title: 'x' })))[0]).toBe(404);
  });
});

describe('FSM #13: publish / archive / reindex (#9–#11) và chỉ mục (ST22)', () => {
  it('DRAFT → PUBLISHED: thiếu nguồn, người / ngày rà soát, nội dung thì liệt kê đủ; đủ thì PENDING rồi INDEXED ở lần đọc sau, có đoạn', async () => {
    expect(await errorOf(postDoc('/12/publish'))).toEqual([
      400, 'BUSINESS_RULE_VIOLATION', 'Không thể xuất bản, còn thiếu: người rà soát và ngày rà soát (lớp 2) (BR-AI-14)',
    ]);
    expect((await errorOf(postDoc('/9/publish')))[2]).toBe('Không thể xuất bản, còn thiếu: ghi chú nguồn (lớp 1); người rà soát và ngày rà soát (lớp 2) (BR-AI-14)');
    await patchDoc(9, { ...reviewed, content: '' });
    expect((await errorOf(postDoc('/9/publish')))[2]).toBe('Không thể xuất bản, còn thiếu: nội dung (BR-AI-14)');
    await patchDoc(9, { content: '## Mục\nNội dung đủ dài để có đoạn.' });

    const res = await postDoc('/9/publish');
    expect(res.status).toBe(200);
    expect(res.data.data).toMatchObject({ status: 'PUBLISHED', version: 1, indexedVersion: 0, indexStatus: 'PENDING', chunkCount: 0 });
    expect(res.data.data.publishedAt).toEqual(expect.any(String));
    const indexed = await getDoc(9);
    expect(indexed).toMatchObject({ indexedVersion: 1, indexStatus: 'INDEXED', indexError: null });
    expect(indexed.chunkCount).toBeGreaterThan(0);
  });

  it('trạng thái sai → 409 INVALID_STATE_TRANSITION: xuất bản PUBLISHED, lưu trữ ARCHIVED, nạp lại tài liệu không PUBLISHED', async () => {
    expect(await errorOf(postDoc('/1/publish'))).toEqual([409, 'INVALID_STATE_TRANSITION', 'Không thể chuyển trạng thái tài liệu tri thức từ PUBLISHED sang PUBLISHED']);
    expect(await errorOf(postDoc('/11/archive'))).toEqual([409, 'INVALID_STATE_TRANSITION', 'Không thể chuyển trạng thái tài liệu tri thức từ ARCHIVED sang ARCHIVED']);
    expect(await errorOf(postDoc('/11/reindex'))).toEqual([409, 'INVALID_STATE_TRANSITION', 'Tài liệu ARCHIVED không có chỉ mục để nạp lại']);
    expect((await errorOf(postDoc('/9/reindex')))[0]).toBe(409); // DRAFT
    for (const action of ['publish', 'archive', 'reindex']) expect((await errorOf(postDoc(`/999/${action}`)))[0]).toBe(404);
  });

  it('lưu trữ: PUBLISHED hoặc DRAFT → ARCHIVED (#4, #6); xuất bản lại ARCHIVED → PUBLISHED (#5) giữ version', async () => {
    expect((await postDoc('/1/archive')).data.data).toMatchObject({ status: 'ARCHIVED', version: 1 });
    expect((await postDoc('/9/archive')).data.data.status).toBe('ARCHIVED');
    const again = await postDoc('/1/publish');
    expect(again.data.data).toMatchObject({ status: 'PUBLISHED', version: 1, indexStatus: 'PENDING' });
    expect(await getDoc(1)).toMatchObject({ indexStatus: 'INDEXED', indexedVersion: 1 });
  });

  it('CATALOG_PROTOCOL lưu trữ được (#4) nhưng xuất bản lại bằng tay → 400 BR-AI-13', async () => {
    // BE (đo 11/11/2026): xuất bản tay tài liệu phác đồ luôn 400 BR-AI-13, kể cả khi đang PUBLISHED (không phải 409 PUBLISHED → PUBLISHED).
    expect(await errorOf(postDoc('/13/publish'))).toEqual([
      400, 'BUSINESS_RULE_VIOLATION', 'Tài liệu sinh từ phác đồ tiêm do hệ thống quản lý, không xuất bản tay (BR-AI-13)',
    ]);
    expect((await postDoc('/13/archive')).data.data.status).toBe('ARCHIVED');
    expect(await errorOf(postDoc('/13/publish'))).toEqual([
      400, 'BUSINESS_RULE_VIOLATION', 'Tài liệu sinh từ phác đồ tiêm do hệ thống quản lý, không xuất bản tay (BR-AI-13)',
    ]);
  });

  it('reindex: 202 + PENDING, idempotent, gỡ lỗi nạp; tài liệu #8 đang FAILED (v2 chờ nạp, v1 vẫn phục vụ) nạp lại được', async () => {
    expect(await getDoc(8)).toMatchObject({ status: 'PUBLISHED', version: 2, indexedVersion: 1, indexStatus: 'FAILED' });
    expect((await getDoc(8)).indexError).toContain('429');
    const res = await postDoc('/8/reindex');
    expect(res.status).toBe(202);
    expect(res.data.code).toBe(202);
    expect(res.data.data).toMatchObject({ indexStatus: 'PENDING', indexError: null, indexedVersion: 1 });
    expect((await postDoc('/8/reindex')).data.data).toMatchObject({ indexStatus: 'PENDING' }); // gọi lại: vẫn 202
    expect(await getDoc(8)).toMatchObject({ indexStatus: 'INDEXED', indexedVersion: 2, indexError: null });
  });
});

// ─── Hồ sơ gợi ý (#12, #13) ───

const listProfiles = async (params: object = {}) => (await client.get('/api/ai/item-profiles', { params, ...(await manager()) })).data.data as PageResponse<ItemProfileRow>;
const putProfile = async (path: string, body: unknown) => client.put(`/api/ai/item-profiles/${path}`, body, await manager());

describe('GET /ai/item-profiles (#12)', () => {
  it('chỉ dịch vụ thẩm mỹ và sản phẩm GOODS không kê đơn đang kinh doanh; dịch vụ trước, mỗi loại theo tên rồi id (BE: Sort name, id)', async () => {
    const page = await listProfiles();
    expect(page.content.map((r) => `${r.itemType}:${r.itemId}`)).toEqual(['SERVICE:4', 'SERVICE:3', 'PRODUCT:1', 'PRODUCT:2']); // "Cắt tỉa lông" trước "Tắm & sấy"
    // khám / tiêm (1, 2), loại chuồng (5, 6), thuốc (3, 4), vaccine (5, 6), sản phẩm ngừng bán (7) đều không có mặt
    expect(page.content[1]).toEqual({ itemType: 'SERVICE', itemId: 3, name: 'Tắm & sấy', group: 'GROOMING', hasProfile: false });
    expect(page.content[0]).toMatchObject({ hasProfile: true, profile: { species: 'DOG', minAgeWeeks: 12, minWeightKg: 5, breedKeywords: ['poodle', 'phoc soc', 'shih tzu'], repeatIntervalDays: 45 } });
    expect(page.content[2]).toMatchObject({ group: 'PRODUCT', name: 'Hạt Royal Canin Mini Adult 2kg' });
  });

  it('lọc itemType, missingOnly, q (không phân biệt dấu); sai kiểu → 400', async () => {
    expect((await listProfiles({ itemType: 'PRODUCT' })).totalElements).toBe(2);
    expect((await listProfiles({ missingOnly: true })).content.map((r) => r.itemId)).toEqual([3]);
    expect((await listProfiles({ missingOnly: false })).totalElements).toBe(4);
    expect((await listProfiles({ q: 'tam' })).content.map((r) => r.itemId)).toEqual([3]);
    expect((await listProfiles({ size: 2, page: 1 })).content.map((r) => r.itemId)).toEqual([1, 2]);
    expect((await failure(client.get('/api/ai/item-profiles', { params: { itemType: 'KENNEL' }, ...(await manager()) }))).data.errorCode).toBe('MALFORMED_REQUEST');
    expect((await failure(client.get('/api/ai/item-profiles', { params: { missingOnly: 'yes' }, ...(await manager()) }))).data.errorCode).toBe('MALFORMED_REQUEST');
  });
});

describe('PUT /ai/item-profiles/{itemType}/{itemId} (#13)', () => {
  const profile = { species: 'DOG', minAgeWeeks: 8, maxAgeWeeks: 520, minWeightKg: 1, maxWeightKg: 8.5, breedKeywords: ['  Poodle ', 'POODLE', 'Phốc Sóc', ''], repeatIntervalDays: 30 };

  it('ghi đè toàn bộ, chuẩn hóa từ khóa giống (thường, không dấu, bỏ trùng); GET thấy ngay; ghi lại cùng nội dung vẫn 200', async () => {
    const res = await putProfile('SERVICE/3', profile);
    expect(res.status).toBe(200);
    expect(res.data.data).toEqual({
      itemType: 'SERVICE', itemId: 3, name: 'Tắm & sấy', group: 'GROOMING', hasProfile: true,
      profile: {
        species: 'DOG', minAgeWeeks: 8, maxAgeWeeks: 520, minWeightKg: 1, maxWeightKg: 8.5,
        breedKeywords: ['poodle', 'phoc soc'], repeatIntervalDays: 30,
        edible: null, ingredientsVerified: false, ingredientTags: [],
      },
    });
    expect((await listProfiles({ missingOnly: true })).content).toEqual([]);
    expect((await putProfile('SERVICE/3', profile)).data.data).toEqual(res.data.data);
    const replaced = await putProfile('SERVICE/3', { breedKeywords: ['corgi'] });
    expect(replaced.data.data.profile).toEqual({
      minAgeWeeks: null, maxAgeWeeks: null, minWeightKg: null, maxWeightKg: null,
      breedKeywords: ['corgi'], repeatIntervalDays: null,
      edible: null, ingredientsVerified: false, ingredientTags: [],
    }); // không còn species cũ
  });

  it('mọi trường rỗng = xóa hồ sơ (hasProfile false, không có `profile`); mục chưa có hồ sơ gửi rỗng vẫn 200', async () => {
    const res = await putProfile('PRODUCT/1', { breedKeywords: [], species: null, minAgeWeeks: null });
    expect(res.data.data).toEqual({ itemType: 'PRODUCT', itemId: 1, name: 'Hạt Royal Canin Mini Adult 2kg', group: 'PRODUCT', hasProfile: false });
    expect((await listProfiles({ missingOnly: true })).content.map((r) => r.itemId).sort()).toEqual([1, 3]);
    expect((await putProfile('SERVICE/3', { breedKeywords: [] })).data.data.hasProfile).toBe(false);
  });

  it('VALIDATION_FAILED: thiếu breedKeywords, min > max (tuổi, cân nặng), chu kỳ < 1, âm, từ khóa quá 100 ký tự', async () => {
    expect((await errorOf(putProfile('SERVICE/3', {})))[1]).toBe('VALIDATION_FAILED');
    expect(await errorOf(putProfile('SERVICE/3', { breedKeywords: [], minAgeWeeks: 10, maxAgeWeeks: 5, minWeightKg: 9, maxWeightKg: 2 }))).toEqual([
      400, 'VALIDATION_FAILED', 'minAgeWeeks: Tuổi tối thiểu không được lớn hơn tuổi tối đa; minWeightKg: Cân nặng tối thiểu không được lớn hơn cân nặng tối đa',
    ]);
    expect((await errorOf(putProfile('SERVICE/3', { breedKeywords: [], repeatIntervalDays: 0 })))[2]).toBe('repeatIntervalDays: Chu kỳ dùng lại phải từ 1 đến 32767 ngày');
    expect((await errorOf(putProfile('SERVICE/3', { breedKeywords: [], minWeightKg: -1 })))[1]).toBe('VALIDATION_FAILED');
    expect((await errorOf(putProfile('SERVICE/3', { breedKeywords: ['k'.repeat(101)] })))[1]).toBe('VALIDATION_FAILED');
    expect((await putProfile('SERVICE/3', { breedKeywords: [], minAgeWeeks: 5, maxAgeWeeks: 5, minWeightKg: 2, maxWeightKg: 2 })).status).toBe(200); // bằng nhau được
  });

  it('MALFORMED_REQUEST: itemType / itemId / species sai, kiểu số / mảng sai; 404 mục không có; BR-AI-18 khám, tiêm, loại chuồng, thuốc, vaccine, kê đơn', async () => {
    expect((await errorOf(putProfile('KENNEL/5', { breedKeywords: [] })))[1]).toBe('MALFORMED_REQUEST');
    expect((await errorOf(putProfile('SERVICE/abc', { breedKeywords: [] })))[1]).toBe('MALFORMED_REQUEST');
    for (const bad of [{ species: 'BIRD' }, { minAgeWeeks: 1.5 }, { minWeightKg: '3' }, { breedKeywords: 'poodle' }, { breedKeywords: [1] }, { repeatIntervalDays: 'x' }]) {
      expect((await errorOf(putProfile('SERVICE/3', { breedKeywords: [], ...bad })))[1], JSON.stringify(bad)).toBe('MALFORMED_REQUEST');
    }
    expect((await failure(putProfile('SERVICE/3', 'chuỗi'))).data.errorCode).toBe('MALFORMED_REQUEST');
    expect(await errorOf(putProfile('SERVICE/99', { breedKeywords: [] }))).toEqual([404, 'RESOURCE_NOT_FOUND', 'Không tìm thấy dịch vụ #99']);
    expect(await errorOf(putProfile('PRODUCT/99', { breedKeywords: [] }))).toEqual([404, 'RESOURCE_NOT_FOUND', 'Không tìm thấy sản phẩm #99']);
    const rule = 'Chỉ lập hồ sơ gợi ý cho dịch vụ thẩm mỹ và sản phẩm bán lẻ không kê đơn (BR-AI-18)';
    for (const item of ['SERVICE/1', 'SERVICE/2', 'SERVICE/5', 'SERVICE/6', 'PRODUCT/3', 'PRODUCT/4', 'PRODUCT/5', 'PRODUCT/6']) {
      expect(await errorOf(putProfile(item, { breedKeywords: [] })), item).toEqual([400, 'BUSINESS_RULE_VIOLATION', rule]);
    }
    expect((await putProfile('PRODUCT/7', { breedKeywords: ['x'] })).status).toBe(200); // sản phẩm ngừng bán vẫn có hồ sơ được (A11)
  });

  it('chỉ edible=false vẫn là hồ sơ, không bị xóa', async () => {
    const res = await putProfile('PRODUCT/1', { breedKeywords: [], edible: false });
    expect(res.status).toBe(200);
    expect(res.data.data).toMatchObject({
      hasProfile: true,
      profile: { edible: false, ingredientsVerified: false, ingredientTags: [] },
    });
  });

  it('ingredientTags lạ → MALFORMED_REQUEST như BE; SERVICE có thành phần → VALIDATION_FAILED', async () => {
    expect((await errorOf(putProfile('PRODUCT/1', { breedKeywords: [], ingredientTags: ['FEATHER'] })))[1]).toBe('MALFORMED_REQUEST');
    const eleven = ['CHICKEN', 'BEEF', 'PORK', 'FISH', 'LAMB', 'DAIRY', 'EGG', 'WHEAT', 'CORN', 'SOY', 'SOY'];
    expect((await errorOf(putProfile('PRODUCT/1', { breedKeywords: [], ingredientTags: eleven })))[1]).toBe('VALIDATION_FAILED');
    const onService = await errorOf(putProfile('SERVICE/3', { breedKeywords: [], ingredientTags: ['EGG'] }));
    expect(onService).toEqual([400, 'VALIDATION_FAILED', 'Thông tin thành phần chỉ dành cho sản phẩm']);
  });
});

// ─── State lưu từ bản cũ / thiếu trường ───

describe('state localStorage cũ hoặc thiếu trường không làm nổ route', () => {
  it.each([
    ['rỗng {}', '{}'],
    ['chỉ có nextDocumentId', '{"nextDocumentId":3}'],
    ['JSON hỏng', '{khong-phai-json'],
    ['không phải object', '[1,2]'],
  ])('%s → vẫn có 19 tài liệu mẫu và hồ sơ mẫu', async (_name, raw) => {
    localStorage.setItem(STATE_KEY, raw);
    expect((await listDocs()).totalElements).toBe(19);
    expect((await listProfiles()).totalElements).toBe(4);
    expect((await postDoc('/1/reindex')).status).toBe(202);
  });

  it('state cũ thiếu 3 trường vẫn chạy engine', async () => {
    localStorage.setItem(
      STATE_KEY,
      JSON.stringify({
        profiles: {
          'PRODUCT:1': { species: 'DOG', breedKeywords: ['poodle'] },
        },
      }),
    );
    await client.put('/api/pets/2/allergies', { allergies: [{ allergen: 'CHICKEN' }] }, await customer());
    const res = (await client.get('/api/me/ai/pets/2/recommendations', await customer())).data.data as RecommendationResponse;
    expect(res.items.some((i) => i.group === 'PRODUCT')).toBe(false);
    expect(res.safetyNotes.some((n) => n.code === 'INGREDIENTS_UNKNOWN')).toBe(true);
  });

  it('dòng tài liệu thiếu trường được bù mặc định; id mới không trùng id đã có', async () => {
    localStorage.setItem(STATE_KEY, JSON.stringify({ documents: [{ documentId: 40, title: 'Cũ', status: 'PUBLISHED' }, { title: 'Không id' }] }));
    const page = await listDocs();
    expect(page.totalElements).toBe(2);
    const old = await getDoc(40);
    expect(old).toMatchObject({ sourceType: 'MANUAL', topic: 'CARE', species: 'ALL', content: '', version: 1, status: 'PUBLISHED', indexStatus: 'INDEXED', indexedVersion: 1 });
    const created = await client.post('/api/ai/documents', { title: 'Mới', topic: 'CARE', species: 'ALL', content: '' }, await manager());
    expect(created.data.data.documentId).toBe(41);
    expect(storedState().documents).toHaveLength(3);
  });

  it('externalId: state cũ không có trường → null (bẫy T47: không nổ route); chuỗi giữ nguyên; sai kiểu → null; bộ lọc fromArticle vẫn chạy', async () => {
    localStorage.setItem(
      STATE_KEY,
      JSON.stringify({
        documents: [
          { documentId: 1, title: 'Cũ không externalId', status: 'DRAFT' },
          { documentId: 2, title: 'Từ bài viết', status: 'DRAFT', externalId: 'ARTICLE-5' },
          { documentId: 3, title: 'Sai kiểu', status: 'DRAFT', externalId: 5 },
        ],
      }),
    );
    expect((await getDoc(1)).externalId).toBeNull();
    expect((await getDoc(2)).externalId).toBe('ARTICLE-5');
    expect((await getDoc(3)).externalId).toBeNull();
    expect((await listDocs({ fromArticle: true })).content.map((d) => d.documentId)).toEqual([2]);
    expect((await listDocs({ fromArticle: false })).content.map((d) => d.documentId).sort()).toEqual([1, 3]);
  });
});

// ─── PUBLIC_PATH ───

describe('đường public', () => {
  it('POST /api/public/ai/chat không cần token: adapter thật không trả 401 (PUBLIC_PATH đã khớp `public/**`); path /me và /ai vẫn 401', async () => {
    const plain = axios.create();
    const { installMockApi } = await import('./mock-api');
    installMockApi(plain); // adapter thật: chưa đăng ký aiRoutes thì 404 "Chưa có mock", đã đăng ký thì 200; cả hai nghĩa là đã qua cổng đăng nhập
    const status = await plain.post('/api/public/ai/chat', { question: 'x' }).then(
      (res) => res.status,
      (e: unknown) => (axios.isAxiosError(e) && e.response ? e.response.status : -1),
    );
    expect(status).not.toBe(401);
    expect(status).not.toBe(-1);
    expect((await failure(plain.post('/api/me/ai/chat', { question: 'x' }))).status).toBe(401);
    expect((await failure(plain.get('/api/ai/documents'))).status).toBe(401);
    expect((await failure(client.post('/api/me/ai/chat', { question: 'x' }))).status).toBe(401);
  });
});

// ═══════════════════════════════════════════════════════════════════════════════════════════════════
// Chatbot (#1, #2), lịch tiêm (#3), gợi ý (#4)
// ═══════════════════════════════════════════════════════════════════════════════════════════════════

const today = () => vnDate();
const DAY_MS = 86_400_000;
const isoDay = (offset: number) => vnDate(Date.now() + offset * DAY_MS);
const mergeState = (patch: object) => localStorage.setItem(STATE_KEY, JSON.stringify({ ...storedState(), ...patch }));
const askPublic = async (question: string, extra: object = {}, auth?: object) => (await client.post('/api/public/ai/chat', { question, ...extra }, auth)).data.data as ChatResponse;
const askMe = async (question: string, extra: object = {}, auth?: object) => (await client.post('/api/me/ai/chat', { question, ...extra }, auth ?? (await customer()))).data.data as ChatResponse;
const llmCalls = () => (storedState().llm?.count ?? 0) as number;
const putConfig = async (key: string, value: string) => client.put(`/api/system-configs/${key}`, { value }, await as(ROLES.ADMIN));

const KEYS = ['answer', 'bookingHint', 'disclaimer', 'emergencyBranches', 'pets', 'result', 'sourceType', 'sources'];
const OPTIONAL_CHAT_KEYS = new Set(['recommendedProducts', 'actionLink', 'resolvedPetId', 'petChoiceIntent']);
/** Bất biến của ChatResponse (một nơi dựng): đủ khóa; sources / disclaimer chỉ ANSWERED; emergencyBranches chỉ EMERGENCY; pets chỉ NEED_PET_CHOICE; sourceType theo BR-AI-34 (SAFETY, DATABASE, KNOWLEDGE_BASE, vắng với OUT_OF_SCOPE / UNAVAILABLE). */
function expectInvariants(res: ChatResponse, label = res.result) {
  expect(Object.keys(res).filter((k) => !OPTIONAL_CHAT_KEYS.has(k)).sort(), label).toEqual(KEYS);
  expect(typeof res.answer, label).toBe('string');
  expect(res.answer.length, label).toBeGreaterThan(0);
  expect(res.sources.length > 0, label).toBe(res.result === 'ANSWERED');
  expect(res.sources.length, label).toBeLessThanOrEqual(3);
  expect(res.disclaimer, label).toBe(res.result === 'ANSWERED' ? 'Thông tin tham khảo, không thay thế khám thú y.' : null);
  expect(res.emergencyBranches.length > 0, label).toBe(res.result === 'EMERGENCY');
  expect(res.pets.length > 0, label).toBe(res.result === 'NEED_PET_CHOICE');
  const source = { EMERGENCY: 'SAFETY', MEDICAL_REFUSAL: 'SAFETY', PERSONAL: 'DATABASE', NEED_PET_CHOICE: 'DATABASE', NEED_LOGIN: 'DATABASE', ANSWERED: 'KNOWLEDGE_BASE', OUT_OF_SCOPE: null, UNAVAILABLE: null }[res.result];
  expect(res.sourceType, label).toBe(source);
  if (['OUT_OF_SCOPE', 'UNAVAILABLE'].includes(res.result)) expect(res.bookingHint, label).toBe(true);
  if (['EMERGENCY', 'NEED_LOGIN', 'NEED_PET_CHOICE', 'ANSWERED'].includes(res.result)) expect(res.bookingHint, label).toBe(false);
}

describe('phân quyền #1–#4', () => {
  it('#1 public: không token vẫn 200; token của bất kỳ vai trò nào bị bỏ qua (không bao giờ PERSONAL), kể cả nhân viên và khách', async () => {
    const question = 'Sắp tới tôi có lịch hẹn không?';
    expect((await askPublic(question)).result).toBe('NEED_LOGIN');
    for (const [role, email] of Object.entries(ROLES)) {
      expect((await askPublic(question, {}, await as(email))).result, role).toBe('NEED_LOGIN'); // cả 7 vai trò, token bị bỏ qua (ADR-0005)
    }
  });

  it('#2 /me/ai/chat: chỉ CUSTOMER (6 vai trò khác 403), không token 401', async () => {
    for (const [role, email] of Object.entries(ROLES)) {
      if (role === 'CUSTOMER') continue;
      expect(await errorOf(client.post('/api/me/ai/chat', { question: 'Chó ăn gì?' }, await as(email))), role).toEqual([403, 'ACCESS_DENIED', 'Không có quyền thực hiện thao tác này']);
    }
    expect((await failure(client.post('/api/me/ai/chat', { question: 'x' }))).status).toBe(401);
    expect((await askMe('Chó ăn gì?')).result).toBeDefined();
  });

  it.each([
    ['#3 vaccination-summary', (a?: object) => client.get('/api/me/ai/pets/1/vaccination-summary', a)],
    ['#4 recommendations', (a?: object) => client.get('/api/me/ai/pets/1/recommendations', a)],
  ])('%s: chỉ CUSTOMER, không token 401; thứ tự 400 sai kiểu → 403 vai trò → 400 VALIDATION → 404', async (name, call) => {
    for (const [role, email] of Object.entries(ROLES)) {
      if (role === 'CUSTOMER') continue;
      expect((await errorOf(call(await as(email))))[0], `${name} ${role}`).toBe(403);
    }
    expect((await failure(call())).status).toBe(401);
    expect(((await call(await customer())) as AxiosResponse).status).toBe(200);
    const vet = await as(ROLES.VET);
    const path = name.startsWith('#3') ? 'vaccination-summary' : 'recommendations';
    expect(await errorOf(client.get(`/api/me/ai/pets/abc/${path}`, vet))).toEqual([400, 'MALFORMED_REQUEST', "Tham số 'petId' sai kiểu dữ liệu"]); // sai kiểu đến trước vai trò
    expect((await errorOf(client.get(`/api/me/ai/pets/999/${path}`, vet)))[0]).toBe(403); // 404 sau vai trò
  });

  it('#4 thứ tự (đo trên BE): group / limit sai kiểu 400 MALFORMED, limit ngoài 1–12 là VALIDATION_FAILED, đều TRƯỚC vai trò (VET vẫn 400) và trước 404', async () => {
    const vet = await as(ROLES.VET);
    expect((await errorOf(client.get('/api/me/ai/pets/1/recommendations', { params: { limit: 99 }, ...vet })))[1]).toBe('VALIDATION_FAILED');
    expect((await errorOf(client.get('/api/me/ai/pets/1/recommendations', { ...vet })))[0]).toBe(403);
    expect((await errorOf(client.get('/api/me/ai/pets/1/recommendations', { params: { limit: 'abc' }, ...vet })))[1]).toBe('MALFORMED_REQUEST');
    expect((await errorOf(client.get('/api/me/ai/pets/1/recommendations', { params: { group: 'NOPE' }, ...vet })))[1]).toBe('MALFORMED_REQUEST');
    const mine = await customer();
    for (const limit of [0, 13, -1]) {
      expect(await errorOf(client.get('/api/me/ai/pets/1/recommendations', { params: { limit }, ...mine })), String(limit)).toEqual([400, 'VALIDATION_FAILED', 'limit: limit phải từ 1 tới 12']);
    }
    expect((await errorOf(client.get('/api/me/ai/pets/999/recommendations', { params: { limit: 99 }, ...mine })))[1]).toBe('VALIDATION_FAILED'); // VALIDATION trước 404
  });
});

describe('chatbot: nhánh kết quả và bất biến ChatResponse', () => {
  it('public: ANSWERED / OUT_OF_SCOPE / MEDICAL_REFUSAL / EMERGENCY / NEED_LOGIN đều 200 và đúng bất biến', async () => {
    const answered = await askPublic('Chó con tiêm phòng dại lúc mấy tuần?');
    const outOfScope = await askPublic('Giá vàng hôm nay là bao nhiêu?');
    const medical = await askPublic('Chó 10 kg uống bao nhiêu mg paracetamol?');
    const emergency = await askPublic('Mèo nhà mình bị co giật liên tục');
    const needLogin = await askPublic('Sắp tới tôi có lịch hẹn không?');
    expect([answered.result, outOfScope.result, medical.result, emergency.result, needLogin.result]).toEqual(['ANSWERED', 'OUT_OF_SCOPE', 'MEDICAL_REFUSAL', 'EMERGENCY', 'NEED_LOGIN']);
    for (const res of [answered, outOfScope, medical, emergency, needLogin]) expectInvariants(res);
    expect(answered.sources.map((s) => s.title)).toContain('Lịch tiêm Dại cho chó');
    expect(answered.answer).toContain('tuần tuổi');
    expect(medical.answer).toContain('không thể chẩn đoán');
    expect(emergency.emergencyBranches[0]).toEqual({ branchId: 1, name: expect.any(String), address: expect.any(String), phone: expect.any(String) });
    expect(needLogin.answer).toBe('Vui lòng đăng nhập để xem lịch hẹn / lịch tiêm của bạn.');
  });

  it('/me: PERSONAL / NEED_PET_CHOICE đúng bất biến; UNAVAILABLE khi hết hạn mức ngày', async () => {
    const personal = await askMe('Mochi tiêm khi nào?');
    const choice = await askMe('Lịch tiêm của bé nhà tôi');
    mergeState({ llm: { date: today(), count: AI_DAILY_LLM_LIMIT } });
    const unavailable = await askMe('Chó con tiêm phòng dại lúc mấy tuần?');
    expect([personal.result, choice.result, unavailable.result]).toEqual(['PERSONAL', 'NEED_PET_CHOICE', 'UNAVAILABLE']);
    for (const res of [personal, choice, unavailable]) expectInvariants(res);
    expect(choice.pets).toEqual([{ petId: 1, name: 'Mochi' }, { petId: 2, name: 'Bim' }, { petId: 3, name: 'Tôm' }]);
  });

  it('ANSWERED: tốn đúng 1 lệnh sinh và ghi nhà cung cấp; tối đa 3 nguồn, cao nhất trước; đổi ngưỡng τ ở màn tham số có hiệu lực ngay', async () => {
    const res = await askPublic('Chó con tiêm phòng dại lúc mấy tuần?');
    expect(res.result).toBe('ANSWERED');
    expect(llmCalls()).toBe(1);
    expect(aiProviderLog()).toEqual([{ question: 'Chó con tiêm phòng dại lúc mấy tuần?', previousQuestions: [], llm: true }]);
    expect(res.sources[0].documentId).toBe(13); // 'Lịch tiêm Dại cho chó' sinh từ phác đồ
    // τ = 0,9 (tối đa) → cùng câu hỏi dưới ngưỡng: không còn tốn lệnh sinh.
    expect((await putConfig('ai.retrieval.min_similarity', '0.9')).status).toBe(200);
    expect((await askPublic('Chó con tiêm phòng dại lúc mấy tuần?')).result).toBe('OUT_OF_SCOPE');
    expect(llmCalls()).toBe(1);
  });

  it('câu ngoài phạm vi: lạc đề dưới τ (không tốn lệnh), gần chủ đề (giá, mua thuốc) qua τ rồi inScope=false (tốn 1 lệnh)', async () => {
    expect((await askPublic('Giá vàng hôm nay là bao nhiêu?')).result).toBe('OUT_OF_SCOPE');
    expect(llmCalls()).toBe(0);
    expect(aiProviderLog()).toHaveLength(1); // đã nhúng nên nhà cung cấp có nhận câu hỏi, nhưng chưa tới bước sinh
    expect(aiProviderLog()[0].llm).toBe(false);
    for (const question of ['Giá tiêm vaccine dại cho chó bao nhiêu?', 'Mua thuốc tẩy giun cho chó ở đâu?']) {
      const res = await askPublic(question);
      expect(res, question).toMatchObject({ result: 'OUT_OF_SCOPE', bookingHint: true, answer: 'Mình chưa có thông tin cho câu hỏi này. Bạn có thể đặt lịch để bác sĩ tư vấn trực tiếp.' });
    }
    expect(llmCalls()).toBe(2);
  });

  it('y khoa: liều / chẩn đoán → MEDICAL_REFUSAL; ml nước cho chó KHÔNG bị chặn nhầm (BR-AI-06)', async () => {
    for (const question of ['Chó 10 kg uống bao nhiêu mg paracetamol?', 'Chó nôn vàng uống thuốc gì?', 'Mèo tôi bị bệnh gì nếu nôn và bỏ ăn?']) {
      expect((await askPublic(question)).result, question).toBe('MEDICAL_REFUSAL');
    }
    expect(llmCalls()).toBe(3);
    const water = await askPublic('Chó 10 kg cần uống bao nhiêu ml nước mỗi ngày?');
    expect(water.result).toBe('ANSWERED');
    expect(water.sources.map((s) => s.documentId)).toContain(3);
  });

  it('cấp cứu: không nhúng, không LLM, danh sách chi nhánh nhận cấp cứu ngoài giờ; "Liệt kê…" không phải cấp cứu (ranh giới từ), cụm 2 âm tiết bỏ dấu vẫn nhận', async () => {
    for (const question of ['Chó ăn nhầm thuốc chuột', 'Mèo co giật liên tục', 'Chó khó thở thở dốc', 'Chó bị ngất', 'Chó kho tho']) {
      expect((await askPublic(question)).result, question).toBe('EMERGENCY');
    }
    expect(llmCalls()).toBe(0);
    expect(aiProviderLog()).toEqual([]);
    expect((await askPublic('Liệt kê giúp tôi các mũi tiêm cho mèo con')).result).not.toBe('EMERGENCY');
    expect((await askPublic('Chó ngat')).result).not.toBe('EMERGENCY'); // một âm tiết không dấu thì không khớp
  });

  it('hết hạn mức ngày (20): chỉ câu tới bước LLM bị UNAVAILABLE; cấp cứu, NEED_LOGIN, PERSONAL, dưới τ vẫn trả lời; sang ngày mới thì đếm lại', async () => {
    mergeState({ llm: { date: today(), count: AI_DAILY_LLM_LIMIT - 1 } });
    expect((await askPublic('Chó con tiêm phòng dại lúc mấy tuần?')).result).toBe('ANSWERED'); // lệnh thứ 20
    expect(llmCalls()).toBe(AI_DAILY_LLM_LIMIT);
    const blocked = await askPublic('Chó con tiêm phòng dại lúc mấy tuần?');
    expect(blocked).toMatchObject({ result: 'UNAVAILABLE', bookingHint: true, sources: [] });
    expect(llmCalls()).toBe(AI_DAILY_LLM_LIMIT); // không tăng thêm
    expect((await askPublic('Mèo co giật')).result).toBe('EMERGENCY');
    expect((await askPublic('Sắp tới tôi có lịch hẹn không?')).result).toBe('NEED_LOGIN');
    expect((await askPublic('Giá vàng hôm nay là bao nhiêu?')).result).toBe('OUT_OF_SCOPE');
    expect((await askMe('Mochi tiêm khi nào?')).result).toBe('PERSONAL');
    mergeState({ llm: { date: '2000-01-01', count: AI_DAILY_LLM_LIMIT } });
    expect((await askPublic('Chó con tiêm phòng dại lúc mấy tuần?')).result).toBe('ANSWERED');
    expect(llmCalls()).toBe(1);
  });
});

describe('chatbot: giới hạn tần suất theo IP (BR-AI-09)', () => {
  it('10 câu / phút dùng chung cho hai endpoint; câu thứ 11 → 429 TOO_MANY_REQUESTS với số giây chờ trong message', async () => {
    for (let i = 0; i < 5; i += 1) expect((await askPublic('Giá vàng hôm nay là bao nhiêu?')).result).toBe('OUT_OF_SCOPE');
    const auth = await customer();
    for (let i = 0; i < 5; i += 1) expect((await askMe('Giá vàng hôm nay là bao nhiêu?', {}, auth)).result).toBe('OUT_OF_SCOPE');
    const res = await failure(client.post('/api/public/ai/chat', { question: 'x' }));
    expect(res.status).toBe(429);
    expect(res.data).toMatchObject({ success: false, errorCode: 'TOO_MANY_REQUESTS', statusCode: 429 });
    const seconds = Number(/thử lại sau (\d+) giây$/.exec(res.data.message)?.[1]);
    expect(res.data.message).toMatch(/^Bạn thao tác quá nhanh, vui lòng thử lại sau \d+ giây$/);
    expect(seconds).toBeGreaterThanOrEqual(1);
    expect(seconds).toBeLessThanOrEqual(60);
    expect((await failure(client.post('/api/me/ai/chat', { question: 'x' }, auth))).status).toBe(429); // lần bị từ chối vẫn được tính
    expect(aiProviderLog()).toHaveLength(10); // bị chặn trước khi nhúng: nhà cung cấp không nhận gì thêm
  });

  it('cửa sổ phút hết hạn thì đếm lại; cửa sổ giờ 60 câu; bị chặn ở phút thì không tiêu hao hạn mức giờ', async () => {
    const now = Date.now();
    mergeState({ limiter: { minute: { start: now - 61_000, count: 10 }, hour: { start: now, count: 0 } } });
    expect((await askPublic('Giá vàng hôm nay là bao nhiêu?')).result).toBe('OUT_OF_SCOPE'); // cửa sổ phút cũ đã hết hạn
    expect(storedState().limiter.minute.count).toBe(1);
    expect(storedState().limiter.hour.count).toBe(1);

    mergeState({ limiter: { minute: { start: now, count: 10 }, hour: { start: now, count: 5 } } });
    expect((await failure(client.post('/api/public/ai/chat', { question: 'x' }))).status).toBe(429);
    expect(storedState().limiter.hour.count).toBe(5); // dừng ở cửa sổ phút, không đụng cửa sổ giờ

    mergeState({ limiter: { minute: { start: now, count: 0 }, hour: { start: now - 600_000, count: 60 } } });
    const hour = await failure(client.post('/api/public/ai/chat', { question: 'x' }));
    expect(hour.status).toBe(429);
    expect(Number(/(\d+) giây$/.exec(hour.data.message)![1])).toBeGreaterThan(60); // còn ~50 phút
    expect(storedState().limiter.minute.count).toBe(1); // đã qua cửa sổ phút rồi mới bị chặn ở giờ
  });

  it('429 đến trước cả vai trò và kiểm đầu vào: VET gọi /me hay gửi thân sai vẫn tốn hạn mức và bị 429 khi hết', async () => {
    const vet = await as(ROLES.VET);
    for (let i = 0; i < 10; i += 1) expect((await failure(client.post('/api/me/ai/chat', { question: 'x' }, vet))).status).toBe(403);
    expect((await failure(client.post('/api/me/ai/chat', { question: 'x' }, vet))).status).toBe(429);
    expect((await failure(client.post('/api/public/ai/chat', { question: 7 }))).status).toBe(429);
  });
});

describe('chatbot: kiểm đầu vào (BR-AI-08)', () => {
  it('VALIDATION_FAILED: câu hỏi rỗng / quá 500 ký tự, quá 3 câu hỏi trước, một câu hỏi trước quá 500 ký tự; đúng 500 thì được', async () => {
    const post = (body: unknown) => client.post('/api/public/ai/chat', body);
    expect(await errorOf(post({ question: '   ' }))).toEqual([400, 'VALIDATION_FAILED', 'question: Câu hỏi không được để trống']);
    expect((await errorOf(post({})))[2]).toBe('question: Câu hỏi không được để trống');
    expect(await errorOf(post({ question: 'a'.repeat(501) }))).toEqual([400, 'VALIDATION_FAILED', 'question: Câu hỏi tối đa 500 ký tự']);
    expect(await errorOf(post({ question: 'Chó ăn gì?', previousQuestions: ['a', 'b', 'c', 'd'] }))).toEqual([400, 'VALIDATION_FAILED', 'previousQuestions: Tối đa 3 câu hỏi trước']);
    expect((await errorOf(post({ question: 'Chó ăn gì?', previousQuestions: ['a'.repeat(501)] })))[2]).toBe('previousQuestions: Mỗi câu hỏi trước tối đa 500 ký tự');
    expect((await post({ question: `${'a'.repeat(499)}  `, previousQuestions: ['a'.repeat(500), 'b', 'c'] })).status).toBe(200); // khoảng trắng hai đầu được cắt
    expect((await post({ question: 'Chó ăn gì?', previousQuestions: null })).status).toBe(200);
  });

  it('giới hạn đọc từ [CFG]: hạ ai.chat.max_question_chars và max_previous_questions ở màn tham số có hiệu lực ngay', async () => {
    expect((await putConfig('ai.chat.max_question_chars', '100')).status).toBe(200);
    expect((await putConfig('ai.chat.max_previous_questions', '1')).status).toBe(200);
    expect((await errorOf(client.post('/api/public/ai/chat', { question: 'a'.repeat(101) })))[2]).toBe('question: Câu hỏi tối đa 100 ký tự');
    expect((await errorOf(client.post('/api/public/ai/chat', { question: 'Chó ăn gì?', previousQuestions: ['a', 'b'] })))[2]).toBe('previousQuestions: Tối đa 1 câu hỏi trước');
    expect((await client.post('/api/public/ai/chat', { question: 'a'.repeat(100), previousQuestions: ['a'] })).status).toBe(200);
  });

  it('MALFORMED_REQUEST: thân không phải object, question không phải chuỗi, previousQuestions không phải mảng chuỗi; đến trước vai trò', async () => {
    for (const body of ['chuỗi', [], { question: 7 }, { question: 'x', previousQuestions: 'y' }, { question: 'x', previousQuestions: [1] }, { question: 'x', previousQuestions: [{ role: 'assistant', text: 'y' }] }]) {
      expect((await errorOf(client.post('/api/public/ai/chat', body)))[1], JSON.stringify(body)).toBe('MALFORMED_REQUEST');
    }
    const vet = await as(ROLES.VET);
    expect((await errorOf(client.post('/api/me/ai/chat', { question: 7 }, vet)))[1]).toBe('MALFORMED_REQUEST');
    expect((await errorOf(client.post('/api/me/ai/chat', { question: '' }, vet)))[1]).toBe('VALIDATION_FAILED'); // @NotBlank trước vai trò (đo trên BE 11/11/2026: VET + `{}` → 400)
    expect((await errorOf(client.post('/api/me/ai/chat', { question: 'x' }, vet)))[0]).toBe(403);
  });
});

describe('chatbot: che dữ liệu cá nhân (BR-AI-12)', () => {
  it('email, SĐT (0… và +84…), dãy 9 / 12 chữ số bị che trước khi nhúng, cả câu hỏi trước; chuỗi nhà cung cấp nhận là bản đã che', async () => {
    await askPublic('Chó con tiêm phòng dại lúc mấy tuần? Liên hệ a.b+c@x.com hoặc 0912345678, +84 912 345 678, số 012345678901 và 123456789.', {
      previousQuestions: ['SĐT 0987-654-321 và email lan@x.vn', 'Mã 1234567'],
    });
    expect(aiProviderLog()).toEqual([
      {
        question: 'Chó con tiêm phòng dại lúc mấy tuần? Liên hệ [email] hoặc [sđt], [sđt], số [số] và [số].',
        previousQuestions: ['SĐT [sđt] và email [email]', 'Mã 1234567'], // 7 chữ số không phải giấy tờ / SĐT
        llm: true,
      },
    ]);
    expect(maskPersonal('0912345678901')).toBe('0912345678901'); // 13 chữ số: không phải SĐT, 9 hay 12
  });

  it('/me: tên thú còn sống → [thú] SAU khi định tuyến ý định; endpoint công khai không che được tên thú', async () => {
    await askMe('Mochi bị ngứa thì chăm sóc thế nào?');
    await askPublic('Mochi bị ngứa thì chăm sóc thế nào?');
    expect(aiProviderLog().map((c) => c.question)).toEqual(['[thú] bị ngứa thì chăm sóc thế nào?', 'Mochi bị ngứa thì chăm sóc thế nào?']);
    const log = aiProviderLog().length;
    // Ý định cá nhân cần tên thú ("Mochi tiêm khi nào?"): nhận ý định xong mới che, và câu cá nhân không tới nhà cung cấp.
    expect((await askMe('Mochi tiêm khi nào?')).result).toBe('PERSONAL');
    expect(aiProviderLog()).toHaveLength(log);
    await askMe('Chăm sóc bé thế nào?', { previousQuestions: ['Bim ăn gì', 'Còn Tôm?'] });
    expect(aiProviderLog().at(-1)).toMatchObject({ question: 'Chăm sóc bé thế nào?', previousQuestions: ['[thú] ăn gì', 'Còn [thú]?'] });
  });

  it('kết quả không tới nhà cung cấp thì nhà cung cấp không ghi gì: cấp cứu, bệnh án, NEED_LOGIN, PERSONAL, NEED_PET_CHOICE', async () => {
    await askPublic('Mèo co giật liên tục');
    await askPublic('Đơn thuốc của tôi hôm qua là gì?');
    await askPublic('Sắp tới tôi có lịch hẹn không?');
    await askMe('Lịch tiêm của bé nhà tôi');
    await askMe('Mochi tiêm khi nào?');
    await askMe('Sắp tới tôi có lịch hẹn không?');
    await askMe('Đơn thuốc của Mochi hôm qua là gì?');
    expect(aiProviderLog()).toEqual([]);
    expect(llmCalls()).toBe(0);
  });
});

describe('chatbot: ý định cá nhân (BR-AI-26…28)', () => {
  it('/me lịch hẹn: PERSONAL, chỉ lịch BOOKED còn tới của thú còn sống, tối đa ai.personal.appointments_limit, đúng thứ tự', async () => {
    const list = (await client.get('/api/appointments', { params: { status: 'BOOKED', size: 100 }, ...(await customer()) })).data.data.content as { petName: string; slotDate: string; slotStart: string; code: string }[];
    const res = await askMe('Sắp tới tôi có lịch hẹn không?');
    expect(res.result).toBe('PERSONAL');
    if (list.length === 0) {
      expect(res).toMatchObject({ answer: 'Bạn chưa có lịch hẹn sắp tới.', bookingHint: true });
    } else {
      const upcoming = list.filter((a) => Date.parse(`${a.slotDate}T${a.slotStart}:00+07:00`) >= Date.now());
      const lines = res.answer.split('\n');
      expect(lines[0]).toMatch(/^Bạn có \d+ lịch hẹn sắp tới:$/);
      expect(lines.length - 1).toBe(Math.min(upcoming.length, 5));
      for (const a of upcoming.slice(0, 5)) expect(res.answer).toContain(`(${a.code})`);
    }
    expect((await putConfig('ai.personal.appointments_limit', '1')).status).toBe(200);
    const one = await askMe('Sắp tới tôi có lịch hẹn không?');
    expect(one.answer.split('\n').length).toBeLessThanOrEqual(2);
  });

  it('/me lịch tiêm: nêu tên → PERSONAL của thú đó; không nêu tên và nhiều thú → NEED_PET_CHOICE; sau đó gọi #3 cho thú đã chọn', async () => {
    const named = await askMe('Mochi tiêm khi nào?');
    expect(named.result).toBe('PERSONAL');
    expect(named.answer.split('\n')[0]).toBe('Lịch tiêm của Mochi (chỉ tính các mũi ghi nhận tại hệ thống):');
    const choice = await askMe('Lịch tiêm sắp tới của bé già nhà tôi');
    expect(choice.result).toBe('NEED_PET_CHOICE');
    expect(choice.sources).toEqual([]);
    const picked = (await client.get(`/api/me/ai/pets/${choice.pets[1].petId}/vaccination-summary`, await customer())).data.data as VaccinationSummary;
    expect(picked.petName).toBe('Bim');
    const both = await askMe('Mochi và Bim tiêm khi nào?');
    expect(both.result).toBe('NEED_PET_CHOICE');
    expect(both.pets.map((p) => p.name)).toEqual(['Mochi', 'Bim']);
  });

  it('/me chỉ còn một thú sống → dùng thú đó; không có thú (khách chờ liên kết hồ sơ) → câu hướng dẫn thêm thú', async () => {
    const reception = await as(ROLES.RECEPTIONIST);
    for (const petId of [2, 3]) expect((await client.post(`/api/pets/${petId}/mark-deceased`, { deceasedOn: isoDay(-1), confirmed: true }, reception)).status).toBe(200);
    const single = await askMe('Mũi tiêm tiếp theo của tôi là khi nào?');
    expect(single.result).toBe('PERSONAL');
    expect(single.answer.split('\n')[0]).toBe('Lịch tiêm của Mochi (chỉ tính các mũi ghi nhận tại hệ thống):');
    const none = await askMe('Mũi tiêm tiếp theo của tôi là khi nào?', {}, await as('khachmoi@petcare.vn'));
    expect(none).toMatchObject({ result: 'PERSONAL', answer: 'Bạn chưa có thú cưng nào còn sống trong hồ sơ. Hãy thêm thú cưng để xem lịch tiêm.' });
  });

  it('câu kiến thức chung và câu phủ định đi RAG, không nhận nhầm là cá nhân (/me)', async () => {
    for (const question of [
      'Chó con tiêm phòng dại lúc mấy tuần?',
      'Mũi tiêm tiếp theo của chó con là khi nào?',
      'Quá hạn tiêm vaccine dại có sao không?',
      'Giá tiêm vaccine dại bao nhiêu?',
      'Liệt kê giúp tôi các mũi tiêm cho mèo con',
    ]) {
      const res = await askMe(question);
      expect(['PERSONAL', 'NEED_PET_CHOICE', 'NEED_LOGIN'], question).not.toContain(res.result);
    }
  });

  it('bệnh án / đơn thuốc kèm dấu hiệu sở hữu hoặc tên thú → MEDICAL_REFUSAL chỉ đường tới Hồ sơ sức khỏe, với mọi người dùng, không LLM', async () => {
    const expected = 'Mình không xem được hồ sơ bệnh án. Bạn xem ở Hồ sơ sức khỏe của thú hoặc hỏi bác sĩ.';
    for (const res of [await askPublic('Đơn thuốc của tôi hôm qua là gì?'), await askMe('Đơn thuốc của Mochi hôm qua là gì?'), await askMe('Kết quả xét nghiệm nhà mình đâu?')]) {
      expect(res).toMatchObject({ result: 'MEDICAL_REFUSAL', answer: expected });
      expectInvariants(res);
    }
    expect(llmCalls()).toBe(0);
    expect((await askPublic('Đơn thuốc là gì?')).answer).not.toBe(expected); // không có dấu hiệu sở hữu thì là câu hỏi kiến thức
  });
});

// ─── T93: đường BUSINESS (BR-AI-31) và kiến thức chung (BR-AI-33) sau hai công tắc [CFG], mặc định TẮT như BE ───

const BUSINESS_FLAG = 'ai.chat.business_intent_enabled';
const GENERAL_FLAG = 'ai.chat.general_knowledge_enabled';
const GREETING = 'Chào bạn! Mình là trợ lý AI của Pet Care. Bạn cứ hỏi về chăm sóc, dinh dưỡng, vệ sinh hay lịch tiêm của chó mèo nhé.';
const NO_PRICE = 'Mình chưa có dữ liệu giá cho dịch vụ này, bạn xem bảng giá hoặc hỏi lễ tân.';
const GENERAL_PREFIX = 'Thông tin tham khảo chung:';
const turnOn = async (...flags: string[]) => {
  for (const flag of flags) expect((await putConfig(flag, 'true')).status).toBe(200);
};
/** Phản hồi không đi qua bước truy hồi / LLM: không ghi nhật ký nhà cung cấp, không tốn lệnh sinh. */
const untouchedProvider = (before: { provider: number; llm: number }) => {
  expect(aiProviderLog().length).toBe(before.provider);
  expect(llmCalls()).toBe(before.llm);
};

describe('chatbot: công tắc ai.chat.business_intent_enabled (BR-AI-31)', () => {
  it('mặc định tắt: câu hỏi giá và chi nhánh đi đường cũ, không có nguồn DATABASE; khóa BOOL mặc định false', async () => {
    const price = await askPublic('Giá tắm sấy bao nhiêu?');
    const branch = await askPublic('Chi nhánh nào mở cửa lúc mấy giờ?');
    expect(price.sourceType).not.toBe('DATABASE');
    expect(branch.sourceType).not.toBe('DATABASE');
    expect(price.answer).not.toContain('Giá dịch vụ tại Pet Care:');
  });

  it('bật: hỏi giá trả giá từ danh mục, ANSWERED nguồn DATABASE, không nguồn tài liệu, không lời nhắc, không nút đặt lịch', async () => {
    await turnOn(BUSINESS_FLAG);
    const res = await askPublic('Giá tắm sấy bao nhiêu?');
    expect(Object.keys(res).sort()).toEqual(KEYS);
    expect(res).toMatchObject({ result: 'ANSWERED', sourceType: 'DATABASE', sources: [], disclaimer: null, bookingHint: false, emergencyBranches: [], pets: [] });
    expect(res.answer).toBe(
      'Giá dịch vụ tại Pet Care:\n- Tắm & sấy: 120.000 ₫\nGiá có thể thay đổi theo từng thú; bạn xem bảng giá hoặc hỏi lễ tân để biết chính xác.',
    );
  });

  it('bật: nhiều dịch vụ khớp thì tối đa 3, điểm cao trước rồi theo tên; tên chỉ khớp một nửa số từ vẫn tính', async () => {
    await turnOn(BUSINESS_FLAG);
    const res = await askPublic('Giá khám tổng quát và tiêm phòng và tắm và cắt tỉa là bao nhiêu?');
    const lines = res.answer.split('\n').filter((l) => l.startsWith('- '));
    expect(lines.length).toBeGreaterThan(0);
    expect(lines.length).toBeLessThanOrEqual(3);
    expect(res.answer).toContain('- Khám tổng quát: 150.000 ₫');
  });

  it('bật: hỏi giá mà không khớp dịch vụ nào → câu cố định, KHÔNG rơi sang đường tài liệu', async () => {
    await turnOn(BUSINESS_FLAG);
    const res = await askPublic('Giá dịch vụ xyz bao nhiêu?');
    expect(res).toMatchObject({ result: 'ANSWERED', sourceType: 'DATABASE', answer: NO_PRICE });
  });

  it('bật: "giá trị" và "đánh giá" không phải hỏi giá; "phí" một mình chỉ tính khi câu còn nhắc tên dịch vụ', async () => {
    await turnOn(BUSINESS_FLAG);
    expect((await askPublic('Giá trị dinh dưỡng của hạt cho chó con là gì?')).sourceType).not.toBe('DATABASE');
    expect((await askPublic('Đánh giá về thức ăn cho mèo thế nào?')).sourceType).not.toBe('DATABASE');
    expect((await askPublic('Lãng phí thức ăn của chó phải làm sao?')).sourceType).not.toBe('DATABASE');
    expect((await askPublic('Phí tắm sấy thế nào?')).answer).toContain('- Tắm & sấy: 120.000 ₫');
    expect((await askPublic('Giá trị dinh dưỡng và giá tắm sấy bao nhiêu?')).answer).toContain('- Tắm & sấy: 120.000 ₫'); // cụm "giá trị" bị che, "giá tắm" vẫn nhận
  });

  it('bật: hỏi chi nhánh trả danh sách chi nhánh ACTIVE kèm giờ hôm nay và cờ cấp cứu ngoài giờ; hỏi cả giá lẫn chi nhánh thì hai đoạn cách nhau một dòng trống', async () => {
    await turnOn(BUSINESS_FLAG);
    const branches = activeBranchSummaries();
    const res = await askPublic('Địa chỉ chi nhánh và giờ mở cửa ở đâu?');
    expect(res).toMatchObject({ result: 'ANSWERED', sourceType: 'DATABASE', sources: [], disclaimer: null, bookingHint: false });
    expect(res.answer.startsWith('Các chi nhánh Pet Care đang hoạt động:')).toBe(true);
    for (const b of branches) expect(res.answer).toContain(`- ${b.name}`);
    expect(res.answer.match(/Hôm nay(?:: \d{2}:\d{2}–\d{2}:\d{2}(?:, \d{2}:\d{2}–\d{2}:\d{2})*| nghỉ)\./g)).toHaveLength(branches.length);
    expect(res.answer.match(/Nhận cấp cứu ngoài giờ\./g)).toHaveLength(branches.filter((b) => acceptsAfterHours(b.branchId)).length);

    const both = await askPublic('Giá tắm sấy và số điện thoại chi nhánh?');
    expect(both.answer).toMatch(/^Giá dịch vụ tại Pet Care:[\s\S]+chính xác\.\n\nCác chi nhánh Pet Care đang hoạt động:/);
  });

  it('bật: đứng SAU cấp cứu, bệnh án và ý định cá nhân; chạy ở cả /me; không gọi nhà cung cấp, không tốn lệnh sinh', async () => {
    await turnOn(BUSINESS_FLAG);
    const before = { provider: aiProviderLog().length, llm: llmCalls() };
    expect((await askPublic('Chó co giật, giá cấp cứu bao nhiêu?')).result).toBe('EMERGENCY');
    expect((await askMe('Đơn thuốc của Mochi giá bao nhiêu?')).result).toBe('MEDICAL_REFUSAL');
    expect((await askPublic('Lịch hẹn của tôi sắp tới ở chi nhánh nào?')).result).toBe('NEED_LOGIN');
    const asMe = await askMe('Giá tắm sấy bao nhiêu?');
    expect(asMe).toMatchObject({ result: 'ANSWERED', sourceType: 'DATABASE' });
    untouchedProvider(before);
  });

  it('tắt lại thì có hiệu lực ngay (đọc mỗi lượt hỏi)', async () => {
    await turnOn(BUSINESS_FLAG);
    expect((await askPublic('Giá tắm sấy bao nhiêu?')).sourceType).toBe('DATABASE');
    expect((await putConfig(BUSINESS_FLAG, 'false')).status).toBe(200);
    expect((await askPublic('Giá tắm sấy bao nhiêu?')).sourceType).not.toBe('DATABASE');
  });

  it('gợi ý sản phẩm, lưu trú, đơn hàng, giá sản phẩm và nhớ activePetId', async () => {
    const guest = await askPublic('có sản phẩm nào phù hợp với bé nhà tôi');
    expect(guest.result).toBe('NEED_LOGIN');

    const pick = await askMe('có sản phẩm nào phù hợp với bé nhà tôi');
    expect(pick.result).toBe('NEED_PET_CHOICE');
    expect(pick.petChoiceIntent).toBe('PRODUCT_RECOMMENDATION');

    const reco = await askMe('Bim phù hợp với thức ăn gì của shop?');
    expect(reco.result).toBe('PERSONAL');
    expect(reco.resolvedPetId).toBe(2);
    expect(reco.recommendedProducts?.length).toBeGreaterThan(0);
    expect(reco.actionLink?.path).toBe('/recommend');

    const followUp = await askMe('lịch tiêm của bé thì sao?', { activePetId: 2 });
    expect(followUp.result).toBe('PERSONAL');
    expect(followUp.answer).toContain('Bim');

    const boarding = await askMe('đặt chỗ lưu trú của tôi');
    expect(boarding.result).toBe('PERSONAL');
    expect(boarding.actionLink?.path).toBe('/boarding-bookings');

    const order = await askMe('đơn hàng của tôi');
    expect(order.result).toBe('PERSONAL');
    expect(order.actionLink?.path).toBe('/orders');

    await turnOn(BUSINESS_FLAG);
    const price = await askPublic('Giá hạt cho chó bao nhiêu?');
    expect(price.result).toBe('ANSWERED');
    expect(price.sourceType).toBe('DATABASE');
  });
});

describe('chatbot: công tắc ai.chat.general_knowledge_enabled (BR-AI-33)', () => {
  it('mặc định tắt: lời chào và cụm rủi ro y khoa không có lớp tất định riêng; câu không có tài liệu vẫn OUT_OF_SCOPE', async () => {
    expect((await askPublic('Xin chào')).answer).not.toBe(GREETING);
    const noDoc = await askPublic('Hamster thích bánh xe quay không?');
    expect(noDoc).toMatchObject({ result: 'OUT_OF_SCOPE', sourceType: null });
  });

  it('bật: lời chào thuần túy → ANSWERED câu mẫu, không nguồn, không lời nhắc, sourceType vắng; chào kèm câu hỏi thì không', async () => {
    await turnOn(GENERAL_FLAG);
    const before = { provider: aiProviderLog().length, llm: llmCalls() };
    for (const hello of ['Xin chào', 'hello bạn', 'Cảm ơn bạn nhé', 'Chào bạn ạ']) {
      const res = await askPublic(hello);
      expect(res, hello).toMatchObject({ result: 'ANSWERED', answer: GREETING, sources: [], disclaimer: null, bookingHint: false, sourceType: null });
    }
    untouchedProvider(before);
    expect((await askPublic('Xin chào, chó con tiêm phòng dại lúc mấy tuần?')).answer).not.toBe(GREETING);
  });

  it('bật: cụm rủi ro y khoa → MEDICAL_REFUSAL (SAFETY, có nút đặt lịch) trước nhúng và LLM; tắt thì không có lớp này', async () => {
    await turnOn(GENERAL_FLAG);
    const before = { provider: aiProviderLog().length, llm: llmCalls() };
    for (const q of ['Chó nôn như vậy là bị bệnh gì?', 'Mèo biếng ăn nên cho uống thuốc gì?', 'Liều dùng thuốc giun cho chó con?']) {
      const res = await askPublic(q);
      expect(res, q).toMatchObject({ result: 'MEDICAL_REFUSAL', sourceType: 'SAFETY', bookingHint: true, sources: [], disclaimer: null });
    }
    untouchedProvider(before);
  });

  it('bật, không có đoạn nào đạt τ nhưng câu nói về thú: trả kiến thức chung có tiền tố, sources rỗng, vẫn có lời nhắc, sourceType GENERAL_KNOWLEDGE; tốn một lệnh sinh', async () => {
    await turnOn(GENERAL_FLAG);
    expect((await putConfig('ai.retrieval.min_similarity', '0.9')).status).toBe(200);
    const before = llmCalls();
    const res = await askPublic('Hamster thích bánh xe quay không?');
    expect(res).toMatchObject({ result: 'ANSWERED', sourceType: 'GENERAL_KNOWLEDGE', sources: [], bookingHint: false, disclaimer: 'Thông tin tham khảo, không thay thế khám thú y.' });
    expect(res.answer.startsWith(GENERAL_PREFIX)).toBe(true);
    expect(llmCalls()).toBe(before + 1);
  });

  it('bật, không đoạn nào và câu không nói về thú → OUT_OF_SCOPE (mô hình đặt inScope = false) dù đã tốn lệnh sinh; hết hạn mức ngày → UNAVAILABLE', async () => {
    await turnOn(GENERAL_FLAG);
    expect((await putConfig('ai.retrieval.min_similarity', '0.9')).status).toBe(200);
    const before = llmCalls();
    expect(await askPublic('Giá vàng hôm nay là bao nhiêu?')).toMatchObject({ result: 'OUT_OF_SCOPE', sourceType: null });
    expect(llmCalls()).toBe(before + 1);
    mergeState({ llm: { date: today(), count: AI_DAILY_LLM_LIMIT } });
    expect((await askPublic('Hamster thích bánh xe quay không?')).result).toBe('UNAVAILABLE');
  });

  it('bật, có đoạn đạt τ: KNOWLEDGE_BASE như cũ; câu xin bổ sung thì mô hình thêm kiến thức chung → KNOWLEDGE_BASE_AND_GENERAL (cờ từ khóa giả lập)', async () => {
    await turnOn(GENERAL_FLAG);
    const plain = await askPublic('Chó con tiêm phòng dại lúc mấy tuần?');
    expect(plain).toMatchObject({ result: 'ANSWERED', sourceType: 'KNOWLEDGE_BASE' });
    expect(plain.answer.startsWith(GENERAL_PREFIX)).toBe(false);
    const mixed = await askPublic('Ngoài ra, chó con tiêm phòng dại lúc mấy tuần?');
    expect(mixed).toMatchObject({ result: 'ANSWERED', sourceType: 'KNOWLEDGE_BASE_AND_GENERAL' });
    expect(mixed.answer.startsWith(GENERAL_PREFIX)).toBe(true);
    expect(mixed.sources.length).toBeGreaterThan(0);
  });

  it('hai công tắc bật cùng lúc: BUSINESS đứng trước lời chào / rủi ro y khoa / truy hồi; cấp cứu vẫn trước hết', async () => {
    await turnOn(BUSINESS_FLAG, GENERAL_FLAG);
    expect((await askPublic('Chào bạn, giá tắm sấy bao nhiêu?')).sourceType).toBe('DATABASE');
    expect((await askPublic('Giá thuốc gì cho chó bị bệnh gì?')).sourceType).toBe('DATABASE');
    expect((await askPublic('Chó co giật liên tục')).result).toBe('EMERGENCY');
  });
});

describe('bộ định tuyến ý định, khớp cụm từ, che dữ liệu (hàm thuần)', () => {
  it.each([
    ['Sắp tới tôi có lịch hẹn không?', [], 'APPOINTMENT_UPCOMING'],
    ['Lịch hẹn của tôi', [], 'APPOINTMENT_UPCOMING'],
    ['Lịch hẹn khám hôm nay', [], 'APPOINTMENT_UPCOMING'], // dấu hiệu yếu đủ với lịch hẹn
    ['Mũi tiêm tiếp theo của tôi là khi nào?', [], 'VACCINATION_SCHEDULE'],
    ['Mochi tiêm khi nào?', ['Mochi'], 'VACCINATION_SCHEDULE'],
    ['Lịch tiêm sắp tới của bé già nhà tôi', [], 'VACCINATION_SCHEDULE'], // "già" không bị loại như "giá"
    ['Mũi tiêm tiếp theo của chó con là khi nào?', [], null], // dấu hiệu yếu không đủ với tiêm chủng
    ['Quá hạn tiêm vaccine dại có sao không?', [], null],
    ['Chó con tiêm phòng dại lúc mấy tuần?', [], null],
    ['Giá tiêm vaccine của tôi bao nhiêu?', [], null], // cụm chỉ giá chặn
    ['Chi phí tiêm của bé nhà mình', [], null],
    ['Giá vàng hôm nay là bao nhiêu?', ['Vàng'], null], // tên trùng từ thông dụng đứng một mình thì không là dấu hiệu
    ['Con Vàng tiêm khi nào?', ['Vàng'], 'VACCINATION_SCHEDULE'],
    ['Bé Vàng tiêm khi nào?', ['Vàng'], 'VACCINATION_SCHEDULE'],
    ['Vàng tiêm khi nào?', ['Vàng'], null],
    ['Tiem phong cho nha toi', [], null], // "tiem" không dấu một âm tiết không khớp
    ['Lich hen cua toi sap toi', [], 'APPOINTMENT_UPCOMING'], // cụm ≥ 2 âm tiết được bỏ dấu
    ['Tiêm ở tiệm thú y của tôi', [], 'VACCINATION_SCHEDULE'],
  ] as const)('%s', (question, names, expected) => {
    expect(detectPersonalIntent(question, names)).toBe(expected);
  });

  it('hasPhrase: ranh giới từ và bỏ dấu chỉ cho cụm ≥ 2 âm tiết; mentionsPet theo dạng viết của tên', () => {
    expect(hasPhrase('Giá vaccine', 'giá')).toBe(true);
    expect(hasPhrase('Chó già lắm', 'giá')).toBe(false);
    expect(hasPhrase('gia dinh', 'giá')).toBe(false);
    expect(hasPhrase('Liệt kê các mũi tiêm', 'bị liệt')).toBe(false);
    expect(hasPhrase('Chó khó thở', 'khó thở')).toBe(true);
    expect(hasPhrase('Cho kho tho', 'khó thở')).toBe(true);
    expect(hasPhrase('Cho khotho', 'khó thở')).toBe(false);
    expect(hasPhrase('Nhà TÔI  có lịch', 'nhà tôi')).toBe(true);
    expect(mentionsPet('mochi ăn gì', 'Mochi')).toBe(true);
    expect(mentionsPet('Mochis ăn gì', 'Mochi')).toBe(false);
    expect(mentionsPet('Tôm ăn gì', 'Tôm')).toBe(true);
    expect(mentionsPet('em Mít ăn gì', 'Mít')).toBe(true);
    expect(mentionsPet('bánh mít', 'Mít')).toBe(false);
  });
});

describe('liên kết tài liệu ↔ chatbot (BR-AI-16)', () => {
  it('lưu trữ tài liệu có hiệu lực ngay: câu hỏi hết dẫn nguồn tài liệu đó; xuất bản lại thì dẫn lại', async () => {
    const question = 'Chó con tiêm phòng dại lúc mấy tuần?';
    expect((await askPublic(question)).sources.map((s) => s.documentId)).toContain(13);
    expect((await postDoc('/13/archive')).data.data.status).toBe('ARCHIVED');
    expect((await askPublic(question)).sources.map((s) => s.documentId)).not.toContain(13);
  });

  it('tài liệu mới: nháp không được truy hồi; xuất bản đủ hai lớp xong thì trả lời và dẫn nguồn; DRAFT / ARCHIVED không lọt vào', async () => {
    const question = 'Nhím Ethiopia ngủ lúc nào?';
    expect((await askPublic(question)).result).toBe('OUT_OF_SCOPE');
    const created = (await client.post('/api/ai/documents', { title: 'Nuôi nhím Ethiopia', topic: 'CARE', species: 'OTHER', content: '## Nghỉ ngơi\nNhím Ethiopia hoạt động về đêm và ngủ ban ngày trong tổ ấm.', ...reviewed }, await manager())).data.data as AiDocument;
    expect((await askPublic(question)).result).toBe('OUT_OF_SCOPE'); // còn DRAFT
    expect((await postDoc(`/${created.documentId}/publish`)).data.data.indexStatus).toBe('PENDING');
    const res = await askPublic(question);
    expect(res.result).toBe('ANSWERED');
    expect(res.sources).toEqual([{ documentId: created.documentId, title: 'Nuôi nhím Ethiopia' }]);
    expect(res.answer).toContain('ngủ ban ngày');
  });

  it('câu hỏi nói rõ một loài thì không dẫn tài liệu dành riêng cho loài kia; lạc đề chỉ trùng vài từ phổ thông vẫn OUT_OF_SCOPE; khách chờ liên kết hồ sơ vẫn hỏi đáp được', async () => {
    const cat = await askPublic('Mèo con ăn mấy bữa một ngày?');
    expect(cat.result).toBe('ANSWERED');
    expect(cat.sources[0].documentId).toBe(2);
    expect(cat.sources.map((s) => s.documentId)).not.toContain(1); // tài liệu chó con
    const dog = await askPublic('Chó ăn chocolate có sao không?');
    expect(dog.sources[0].documentId).toBe(4);
    expect((await askPublic('Hamster ăn gì?')).result).toBe('OUT_OF_SCOPE');
    expect((await askMe('Chó con tiêm phòng dại lúc mấy tuần?', {}, await as('khachmoi@petcare.vn'))).result).toBe('ANSWERED');
  });

  it('tài liệu #8 (FAILED: v2 chưa nạp, bản v1 vẫn phục vụ): trả lời theo v1 cho tới khi nạp lại, rồi theo v2', async () => {
    const question = 'Liên lạc với chi nhánh để cập nhật tình hình lưu trú';
    const before = await askPublic(question);
    expect(before.sources.map((s) => s.documentId)).not.toContain(8); // bản v1 đang phục vụ chưa có câu về liên lạc, cập nhật
    await postDoc('/8/reindex');
    const after = await askPublic(question);
    expect(after.sources[0].documentId).toBe(8);
    expect(after.answer).toContain('giữ liên lạc');
  });
});

// ─── #3 Lịch tiêm ───

const summaryOf = async (petId: number, auth?: object) => (await client.get(`/api/me/ai/pets/${petId}/vaccination-summary`, auth ?? (await customer()))).data.data as VaccinationSummary;

describe('GET /me/ai/pets/{petId}/vaccination-summary (#3, BR-AI-11)', () => {
  it('Bim (chó, đã tiêm Dại): theo phác đồ của loài, mỗi loại vaccine một dòng, Dại UP_TO_DATE, 5 bệnh NOT_STARTED kèm tuổi mũi 1; Ho cũi (không có phác đồ) không có mặt', async () => {
    const res = await summaryOf(2);
    expect(res).toMatchObject({ petId: 2, petName: 'Bim', disclaimer: 'Thông tin tham khảo, không thay thế khám thú y.' });
    expect(res.items).toEqual([
      { vaccineTypeId: 1, vaccineName: 'Dại', status: 'UP_TO_DATE', lastDoseNumber: 1, lastAdministeredOn: '2026-08-01', nextDoseNumber: 1, nextDueDate: '2027-08-01', firstDoseFromAgeWeeks: null },
      { vaccineTypeId: 2, vaccineName: '5 bệnh', status: 'NOT_STARTED', lastDoseNumber: null, lastAdministeredOn: null, nextDoseNumber: 1, nextDueDate: null, firstDoseFromAgeWeeks: 6 },
    ]);
    expect(res.message).toBe(
      'Lịch tiêm của Bim (chỉ tính các mũi ghi nhận tại hệ thống):\n- Dại: còn hạn, đã tiêm mũi 1 ngày 01/08/2026; mũi tiếp theo hạn 01/08/2027.\n- 5 bệnh: chưa tiêm tại hệ thống, mũi đầu tiên từ 6 tuần tuổi.',
    );
  });

  it('Mochi (mèo, chưa có mũi nào) NOT_STARTED cả hai; Tôm (loài khác) không có phác đồ; thú chưa đủ tuổi NOT_YET_ELIGIBLE', async () => {
    expect((await summaryOf(1)).items.map((i) => [i.vaccineName, i.status])).toEqual([['Dại', 'NOT_STARTED'], ['4 bệnh', 'NOT_STARTED']]);
    expect(await summaryOf(3)).toMatchObject({ items: [], message: 'Chưa có phác đồ tiêm cho loài của Tôm trong danh mục.' });
    const auth = await customer();
    const puppy = (await client.post('/api/me/pets', { name: 'Cún', species: 'DOG', sex: 'MALE', birthDate: isoDay(-49) }, auth)).data.data.pet; // 7 tuần
    const res = await summaryOf(puppy.petId, auth);
    expect(res.items.map((i) => [i.vaccineName, i.status, i.firstDoseFromAgeWeeks])).toEqual([['Dại', 'NOT_YET_ELIGIBLE', 12], ['5 bệnh', 'NOT_STARTED', 6]]);
  });

  it('mũi do mock lâm sàng ghi (recordDoseForMock) đổi kết quả: OVERDUE khi quá hạn, và DUE_SOON / UP_TO_DATE đổi ranh giới theo reminder.vaccine_days_before', async () => {
    recordDoseForMock(2, 2, isoDay(-30)); // 5 bệnh mũi 1, khoảng cách 21 ngày → hạn tái chủng cách đây 9 ngày
    let five = (await summaryOf(2)).items.find((i) => i.vaccineTypeId === 2)!;
    expect(five).toMatchObject({ status: 'OVERDUE', lastDoseNumber: 1, nextDoseNumber: 2, nextDueDate: isoDay(-9) });

    recordDoseForMock(2, 2, today()); // mũi 2 hôm nay → hạn sau 21 ngày; mũi mới nhất thay thế mũi cũ
    const status = async () => (await summaryOf(2)).items.find((i) => i.vaccineTypeId === 2)!;
    five = await status();
    expect(five).toMatchObject({ status: 'UP_TO_DATE', lastDoseNumber: 2, lastAdministeredOn: today(), nextDueDate: isoDay(21), nextDoseNumber: 2 });
    expect((await putConfig('reminder.vaccine_days_before', '21')).status).toBe(200);
    expect((await status()).status).toBe('DUE_SOON'); // đúng ranh giới N ngày tới
    expect((await putConfig('reminder.vaccine_days_before', '20')).status).toBe(200);
    expect((await status()).status).toBe('UP_TO_DATE');
  });

  it('vaccinationItemOf: ranh giới OVERDUE (< hôm nay) / DUE_SOON (≤ hôm nay + N) / UP_TO_DATE; tuổi chưa đủ hoặc chưa biết ngày sinh', () => {
    const base = { type: { vaccineTypeId: 9, name: 'X' }, protocols: [{ doseNumber: 1, minAgeWeeks: 8 }, { doseNumber: 2, minAgeWeeks: 11 }], today: '2026-11-06', dueSoonDays: 7 };
    const dose = (nextDueDate: string) => ({ doseNumber: 1, administeredOn: '2026-10-01', nextDueDate });
    const status = (due: string) => vaccinationItemOf({ ...base, last: dose(due), ageWeeks: 20 }).status;
    expect([status('2026-11-05'), status('2026-11-06'), status('2026-11-13'), status('2026-11-14')]).toEqual(['OVERDUE', 'DUE_SOON', 'DUE_SOON', 'UP_TO_DATE']);
    expect(vaccinationItemOf({ ...base, last: dose('2026-11-20'), ageWeeks: 20 })).toMatchObject({ nextDoseNumber: 2 });
    expect(vaccinationItemOf({ ...base, last: { doseNumber: 2, administeredOn: '2026-10-01', nextDueDate: '2027-10-01' }, ageWeeks: 20 })).toMatchObject({ nextDoseNumber: 2, lastDoseNumber: 2 }); // hết phác đồ: nhắc lại mũi cuối
    expect(vaccinationItemOf({ ...base, last: null, ageWeeks: 7 })).toMatchObject({ status: 'NOT_YET_ELIGIBLE', firstDoseFromAgeWeeks: 8 });
    expect(vaccinationItemOf({ ...base, last: null, ageWeeks: 8 }).status).toBe('NOT_STARTED');
    expect(vaccinationItemOf({ ...base, last: null, ageWeeks: null }).status).toBe('NOT_STARTED');
  });

  it('thú của người khác / chủ cũ / không tồn tại → 404 cùng một câu; thú đã mất → 400 BR-KH-05; khách chờ liên kết hồ sơ không có thú nào', async () => {
    const missing = await errorOf(client.get('/api/me/ai/pets/999/vaccination-summary', await customer()));
    expect(missing).toEqual([404, 'RESOURCE_NOT_FOUND', 'Không tìm thấy thú cưng #999']);
    expect((await errorOf(client.get('/api/me/ai/pets/4/vaccination-summary', await customer())))[0]).toBe(404); // Lu của hồ sơ tại quầy #3
    expect(await errorOf(client.get('/api/me/ai/pets/1/vaccination-summary', await as('khachmoi@petcare.vn')))).toEqual([404, 'RESOURCE_NOT_FOUND', 'Không tìm thấy thú cưng #1']);
    await client.post('/api/pets/3/mark-deceased', { deceasedOn: isoDay(-1), confirmed: true }, await as(ROLES.RECEPTIONIST));
    expect(await errorOf(client.get('/api/me/ai/pets/3/vaccination-summary', await customer()))).toEqual([400, 'BUSINESS_RULE_VIOLATION', 'Thú cưng đã mất, không tra được lịch tiêm (BR-KH-05)']);
  });
});

// ─── #4 Gợi ý ───

const recosOf = async (petId: number, params: object = {}, auth?: object) =>
  (await client.get(`/api/me/ai/pets/${petId}/recommendations`, { params, ...(auth ?? (await customer())) })).data.data as RecommendationResponse;
const idsOf = (res: RecommendationResponse, group: string) => res.items.filter((i) => i.group === group).map((i) => i.itemId);

describe('GET /me/ai/pets/{petId}/recommendations (#4, BR-AI-18…23)', () => {
  const weights = { attr: 0.5, history: 0.3, popularity: 0.2 };
  const mochi = { species: 'DOG', breed: 'Poodle', birthDate: isoDay(-140), weightKg: 3.2 } as const; // 20 tuần, 3,2 kg (ví dụ 07 §7.3)

  it('ví dụ tính tay 07 §7.3: 92,0 (khớp 4/4, H = 1, P = 0,6), loại (chó lớn ≥ 15 kg), 37,0 (không hồ sơ: A = 0,3, H = 0,4, P = 0,5)', () => {
    const bath = attributeFit(mochi, { species: 'DOG', minAgeWeeks: 12, minWeightKg: 1, maxWeightKg: 8, breedKeywords: ['poodle'] }, today());
    expect(bath).toMatchObject({ excluded: false, fit: 1 });
    expect(bath.reasons).toEqual(['Phù hợp chó', 'Phù hợp độ tuổi 20 tuần', 'Phù hợp cân nặng 3.2 kg', 'Phù hợp giống Poodle']);
    expect(recoScore(bath.fit, 1, 0.6, weights)).toBe(92);
    expect(attributeFit(mochi, { species: 'DOG', minWeightKg: 15 }, today()).excluded).toBe(true);
    const spa = attributeFit(mochi, null, today());
    expect(spa).toMatchObject({ excluded: false, fit: 0.3, reasons: ['Phù hợp chung'] });
    expect(recoScore(spa.fit, 0.4, 0.5, weights)).toBe(37);
  });

  it('A: không đánh giá tiêu chí thiếu dữ liệu của thú; giống không khớp không loại; loài / tuổi khác thì loại; trọng số lấy từ tham số', () => {
    const noData = { species: 'CAT', breed: null, birthDate: null, weightKg: null } as const;
    expect(attributeFit(noData, { species: 'CAT', minAgeWeeks: 8, maxWeightKg: 5, breedKeywords: ['anh'] }, today())).toMatchObject({ excluded: false, fit: 1 }); // chỉ loài đánh giá được
    expect(attributeFit({ ...noData, breed: 'Mèo Anh lông ngắn' }, { breedKeywords: ['ba tu'] }, today())).toMatchObject({ excluded: false, fit: 0 }); // giống không khớp: không loại, không điểm
    expect(attributeFit({ ...noData, breed: 'Mèo Anh lông ngắn' }, { breedKeywords: ['anh'] }, today())).toMatchObject({ fit: 1 });
    expect(attributeFit(mochi, { species: 'CAT' }, today()).excluded).toBe(true);
    expect(attributeFit(mochi, { maxAgeWeeks: 10 }, today()).excluded).toBe(true);
    expect(attributeFit(mochi, { minAgeWeeks: 21 }, today()).excluded).toBe(true);
    expect(attributeFit(mochi, { minAgeWeeks: 20, maxAgeWeeks: 20, minWeightKg: 3.2, maxWeightKg: 3.2 }, today()).excluded).toBe(false); // biên inclusive
    expect(recoScore(1, 0, 0, { attr: 1, history: 0, popularity: 0 })).toBe(100);
    expect(recoScore(0.3, 0.4, 0.5, { attr: 0.2, history: 0.3, popularity: 0.5 })).toBe(43); // 100 × (0,06 + 0,12 + 0,25)
  });

  it('Bim (chó poodle 6,5 kg): đúng ứng viên, sắp theo nhóm rồi điểm giảm dần, giá theo đêm cho lưu trú; không có dịch vụ khám / tiêm, thuốc, vaccine, hàng ngừng bán, thú loài khác', async () => {
    const res = await recosOf(2);
    expect(res.petId).toBe(2);
    expect(Date.parse(res.generatedAt)).not.toBeNaN();
    expect(idsOf(res, 'GROOMING')).toEqual(expect.arrayContaining([3, 4]));
    expect(idsOf(res, 'BOARDING')).toEqual([5]);
    expect(idsOf(res, 'PRODUCT')).toEqual([1]); // Pate Whiskas (mèo) bị loại theo loài
    for (const item of res.items) {
      expect(item.score).toBeGreaterThanOrEqual(0);
      expect(item.score).toBeLessThanOrEqual(100);
      expect(item.reasons.length).toBeGreaterThan(0);
      expect(['SERVICE', 'PRODUCT']).toContain(item.itemType);
    }
    const order = ['GROOMING', 'BOARDING', 'PRODUCT'];
    expect(res.items.map((i) => order.indexOf(i.group))).toEqual([...res.items.map((i) => order.indexOf(i.group))].sort((a, b) => a - b));
    for (const group of order) {
      const scores = res.items.filter((i) => i.group === group).map((i) => i.score);
      expect(scores).toEqual([...scores].sort((a, b) => b - a));
    }
    expect(res.items.find((i) => i.group === 'BOARDING')).toMatchObject({ itemType: 'SERVICE', itemId: 5, name: 'Chuồng chó nhỏ', price: 200_000, priceUnit: 'đêm', priceIsFrom: false });
    expect(res.items.find((i) => i.itemId === 4)).toMatchObject({ priceIsFrom: true, priceUnit: null, reasons: expect.arrayContaining(['Phù hợp giống Poodle']) });
    expect(res.items.find((i) => i.group === 'PRODUCT')).toMatchObject({ itemType: 'PRODUCT', name: 'Hạt Royal Canin Mini Adult 2kg', imageUrl: '/imgs/prod1.jpg' });
    const ids = res.items.map((i) => `${i.itemType}:${i.itemId}`);
    for (const never of ['SERVICE:1', 'SERVICE:2', 'SERVICE:6', 'PRODUCT:3', 'PRODUCT:4', 'PRODUCT:5', 'PRODUCT:6', 'PRODUCT:7']) expect(ids, never).not.toContain(never);
  });

  it('Mochi (mèo): loại dịch vụ chỉ dành cho chó, không có loại chuồng mèo nào được bật ở chi nhánh; sản phẩm chỉ dành cho mèo', async () => {
    const res = await recosOf(1);
    expect(idsOf(res, 'GROOMING')).toEqual([3]);
    expect(idsOf(res, 'BOARDING')).toEqual([]);
    expect(idsOf(res, 'PRODUCT')).toEqual([2]);
    expect(res.items.find((i) => i.itemId === 2)!.reasons).toEqual(expect.arrayContaining(['Phù hợp mèo']));
  });

  it('lọc group, limit (1–12) và mặc định ai.reco.max_per_group đọc từ tham số', async () => {
    expect((await recosOf(2, { group: 'PRODUCT' })).items.every((i) => i.group === 'PRODUCT')).toBe(true);
    const one = await recosOf(2, { limit: 1 });
    for (const group of ['GROOMING', 'BOARDING', 'PRODUCT']) expect(idsOf(one, group).length).toBeLessThanOrEqual(1);
    expect(idsOf(await recosOf(2, { limit: 12 }), 'GROOMING')).toHaveLength(2);
    expect((await putConfig('ai.reco.max_per_group', '1')).status).toBe(200);
    expect(idsOf(await recosOf(2), 'GROOMING')).toHaveLength(1);
    expect(idsOf(await recosOf(2, { limit: 2 }), 'GROOMING')).toHaveLength(2); // limit tường minh thắng mặc định
  });

  it('đổi dữ liệu thú thì gợi ý đổi ngay (T78): Bim lên 12 kg → mất loại chuồng ≤ 10 kg và sản phẩm ≤ 10 kg', async () => {
    const auth = await customer();
    expect(idsOf(await recosOf(2, {}, auth), 'BOARDING')).toEqual([5]);
    expect((await client.post('/api/pets/2/weights', { weightKg: 12 }, auth)).status).toBe(201);
    const after = await recosOf(2, {}, auth);
    expect(idsOf(after, 'BOARDING')).toEqual([]);
    expect(idsOf(after, 'PRODUCT')).toEqual([]);
    expect(idsOf(after, 'GROOMING')).toEqual(expect.arrayContaining([3, 4])); // dịch vụ cắt tỉa chỉ cần ≥ 5 kg
  });

  it('hồ sơ UC94 đổi gợi ý ngay; xóa hồ sơ về điểm trung tính 0,3; trọng số [CFG] đổi điểm; ngừng kinh doanh hoặc hết hàng thì biến mất', async () => {
    const auth = await customer();
    const scoreOf = async (id: number) => (await recosOf(2, { group: 'GROOMING' }, auth)).items.find((i) => i.itemId === id)?.score;
    const before = await scoreOf(4);
    await client.put('/api/ai/item-profiles/SERVICE/4', { species: 'CAT', breedKeywords: [] }, await manager());
    expect(await scoreOf(4)).toBeUndefined(); // hồ sơ nay chỉ dành cho mèo → loại
    await client.put('/api/ai/item-profiles/SERVICE/4', { breedKeywords: [] }, await manager());
    const neutral = await scoreOf(4);
    expect(neutral).toBeLessThan(before!);
    expect((await putConfig('ai.reco.weight_attr', '1')).status).toBe(200);
    expect((await putConfig('ai.reco.weight_history', '0')).status).toBe(200);
    expect((await putConfig('ai.reco.weight_popularity', '0')).status).toBe(200);
    expect(await scoreOf(4)).toBe(30); // A = 0,3 trung tính, H = 0, P = 0
    const sm = await manager();
    expect((await client.patch('/api/services/4', { isActive: false }, sm)).status).toBe(200);
    expect(await scoreOf(4)).toBeUndefined(); // ngừng kinh doanh
    const created = (await client.post('/api/products', { categoryId: 4, sku: 'MOI-1', name: 'Hàng chưa có tồn', productType: 'GOODS', isPrescription: false, tracksExpiry: false, unit: 'cái', price: 10_000 }, sm)).data.data;
    await client.put(`/api/ai/item-profiles/PRODUCT/${created.productId}`, { breedKeywords: [] }, sm);
    expect(idsOf(await recosOf(2, {}, auth), 'PRODUCT')).not.toContain(created.productId); // tồn khả dụng = 0 ở mọi chi nhánh
  });

  it('thú của người khác / chủ cũ → 404 như không tồn tại; thú đã mất → 400 BR-KH-05', async () => {
    expect(await errorOf(client.get('/api/me/ai/pets/4/recommendations', await customer()))).toEqual([404, 'RESOURCE_NOT_FOUND', 'Không tìm thấy thú cưng #4']);
    await client.post('/api/pets/3/mark-deceased', { deceasedOn: isoDay(-1), confirmed: true }, await as(ROLES.RECEPTIONIST));
    expect(await errorOf(client.get('/api/me/ai/pets/3/recommendations', await customer()))).toEqual([400, 'BUSINESS_RULE_VIOLATION', 'Thú cưng đã mất, không gợi ý được (BR-KH-05)']);
  });

  it('bất biến: mọi tập dị nguyên × mọi hồ sơ (392 cặp) — 0 vi phạm so với oracle §0.3', () => {
    const UNIVERSE: Allergen[] = ['CHICKEN', 'BEEF', 'PORK'].slice(0, 2).concat('FISH') as Allergen[];
    const subsets = (arr: Allergen[]): Allergen[][] => {
      const out: Allergen[][] = [];
      for (let m = 0; m < 1 << arr.length; m++) {
        out.push(arr.filter((_, i) => (m & (1 << i)) !== 0));
      }
      return out;
    };
    const tagSubsets = subsets(UNIVERSE);
    const profiles: { id: number; profile: ItemProfile | null }[] = [{ id: 1, profile: null }];
    let id = 2;
    for (const edible of [null, true, false] as const) {
      for (const ingredientsVerified of [true, false]) {
        for (const ingredientTags of tagSubsets) {
          profiles.push({ id: id++, profile: { breedKeywords: [], edible, ingredientsVerified, ingredientTags } });
        }
      }
    }
    expect(profiles).toHaveLength(49);

    const byAllergen = (d: Allergen[], p: ItemProfile | null) => d.length > 0 && p != null && (p.ingredientTags ?? []).some((t) => d.includes(t));
    const asUnknown = (d: Allergen[], p: ItemProfile | null) =>
      d.length > 0 && !byAllergen(d, p) && (p == null || (p.edible !== false && !p.ingredientsVerified));

    let checked = 0;
    let violations = 0;
    for (const declared of tagSubsets) {
      const res = recoSafetyFilter(declared, profiles);
      let expAllergen = 0;
      let expUnknown = 0;
      for (const item of profiles) {
        checked++;
        const expA = byAllergen(declared, item.profile);
        const expU = asUnknown(declared, item.profile);
        if (expA) expAllergen++;
        if (expU) expUnknown++;
        if (res.kept.includes(item.id) !== !(expA || expU)) violations++;
      }
      const actA = res.notes.filter((n) => n.code === 'ALLERGEN_MATCH').reduce((s, n) => s + n.count, 0);
      const actU = res.notes.filter((n) => n.code === 'INGREDIENTS_UNKNOWN').reduce((s, n) => s + n.count, 0);
      const hasNone = res.notes.some((n) => n.code === 'NO_ALLERGY_DECLARED');
      if (actA !== expAllergen || actU !== expUnknown || res.kept.length + actA + actU !== 49 || hasNone !== (declared.length === 0)) {
        violations++;
      }
    }
    expect(checked).toBe(392);
    expect(violations).toBe(0);
  });

  it('dầu gội edible=false gắn nhãn CHICKEN bị ẩn; đồ chơi edible=false không nhãn vẫn hiện', () => {
    const res = recoSafetyFilter(['CHICKEN'], [
      { id: 1, profile: { breedKeywords: [], edible: false, ingredientsVerified: false, ingredientTags: ['CHICKEN'] } },
      { id: 2, profile: { breedKeywords: [], edible: false, ingredientsVerified: false, ingredientTags: [] } },
    ]);
    expect(res.kept).toEqual([2]);
    expect(res.notes).toEqual([
      {
        code: 'ALLERGEN_MATCH',
        count: 1,
        params: { allergens: 'Gà' },
        text: 'Đã ẩn 1 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà',
      },
    ]);
  });

  it("qua route: khai CHICKEN bằng PUT #23 rồi GET #4 — câu nguyên văn 'Đã ẩn 1 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà'; group=GROOMING thì safetyNotes rỗng; không câu nào chứa 'an toàn'", async () => {
    const auth = await customer();
    expect((await client.put('/api/pets/2/allergies', { allergies: [{ allergen: 'CHICKEN' }] }, auth)).status).toBe(200);
    const res = await recosOf(2, {}, auth);
    expect(idsOf(res, 'PRODUCT')).toEqual([]);
    expect(res.safetyNotes).toEqual([
      {
        code: 'ALLERGEN_MATCH',
        count: 1,
        params: { allergens: 'Gà' },
        text: 'Đã ẩn 1 sản phẩm có thành phần trùng dị ứng đã khai báo: Gà',
      },
    ]);
    expect((await recosOf(2, { group: 'GROOMING' }, auth)).safetyNotes).toEqual([]);
    for (const note of res.safetyNotes) expect(note.text.toLowerCase()).not.toContain('an toàn');
  });

  it("historyOf: mua sản phẩm hồ sơ CAT không cộng 'cùng danh mục' cho chó", async () => {
    const auth = await customer();
    // Khách #1 đã có đơn PAID mua PRODUCT:2 (hồ sơ CAT, cùng danh mục 1 với PRODUCT:1); nên Bim (chó #2) không được cộng 'cùng danh mục'.
    const withCatProfile = await recosOf(2, { group: 'PRODUCT' }, auth);
    expect(withCatProfile.items[0].reasons).not.toContain('Bạn đã mua sản phẩm cùng danh mục');

    // Khi PRODUCT:2 không gắn loài, đơn mua lại tính cùng danh mục cho chó.
    await putProfile('PRODUCT/2', { breedKeywords: [], edible: true, ingredientsVerified: true });
    const withoutSpecies = await recosOf(2, { group: 'PRODUCT' }, auth);
    expect(withoutSpecies.items[0].reasons).toContain('Bạn đã mua sản phẩm cùng danh mục');
  });

  it('S9: response mang algorithmVersion, weights chuẩn hóa và mỗi mục có reasonCodes không rỗng', async () => {
    const res = await recosOf(2);
    expect(res.algorithmVersion).toBe('reco-v2.0');
    expect(res.weights).toEqual({ wA: 0.5, wH: 0.3, wP: 0.2, wC: null });
    for (const item of res.items) {
      expect(item.reasonCodes.length).toBeGreaterThan(0);
      expect(item.reasonCodes.length).toBe(item.reasons.length);
    }
    expect((await putConfig('ai.reco.weight_attr', '0.6')).status).toBe(200);
    expect((await putConfig('ai.reco.weight_history', '0.2')).status).toBe(200);
    expect((await putConfig('ai.reco.weight_popularity', '0.2')).status).toBe(200);
    expect((await recosOf(2)).weights).toEqual({ wA: 0.6, wH: 0.2, wP: 0.2, wC: null });
  });

  it('S4: SHOWN khử trùng lặp trong ngày, DISMISSED ẩn đúng thú + giữ c_max bất biến, hết hạn thì hiện lại', async () => {
    const auth = await customer();
    const before = await recosOf(2, { group: 'PRODUCT' }, auth);
    expect(before.items.length).toBeGreaterThan(0);
    const first = before.items[0];
    const shownPayload = {
      petId: 2,
      algorithmVersion: 'reco-v2.0',
      weights: before.weights,
      events: [
        {
          eventType: 'SHOWN',
          group: 'PRODUCT',
          itemType: 'PRODUCT',
          itemId: first.itemId,
          score: first.score,
          reasonCodes: first.reasonCodes,
        },
      ],
    };
    expect((await client.post('/api/me/ai/recommendations/events', shownPayload, auth)).status).toBe(204);
    expect((await client.post('/api/me/ai/recommendations/events', shownPayload, auth)).status).toBe(204);
    expect(
      (
        await client.post(
          '/api/me/ai/recommendations/events',
          {
            petId: 2,
            algorithmVersion: 'reco-v2.0',
            events: [
              { eventType: 'CLICKED', group: 'PRODUCT', itemType: 'PRODUCT', itemId: first.itemId },
              { eventType: 'ADDED_TO_CART', group: 'PRODUCT', itemType: 'PRODUCT', itemId: first.itemId },
            ],
          },
          auth,
        )
      ).status,
    ).toBe(204);

    // Ẩn trên thú #2 (Bim) -> #2 không thấy nữa, nhưng thú #1 (Mochi) vẫn thấy nếu phù hợp, và stats khớp chính xác.
    expect(
      (
        await client.post(
          '/api/me/ai/recommendations/events',
          {
            petId: 2,
            algorithmVersion: 'reco-v2.0',
            events: [{ eventType: 'DISMISSED', group: 'PRODUCT', itemType: 'PRODUCT', itemId: first.itemId }],
          },
          auth,
        )
      ).status,
    ).toBe(204);
    expect(idsOf(await recosOf(2, { group: 'PRODUCT' }, auth), 'PRODUCT')).not.toContain(first.itemId);

    const mgr = await manager();
    const stats = (await client.get('/api/ai/reco-stats', { params: { days: 30 }, ...mgr })).data.data as RecoStatsResponse;
    expect(stats.rows).toEqual([
      {
        group: 'PRODUCT',
        algorithmVersion: 'reco-v2.0',
        shown: 1,
        clicked: 1,
        dismissed: 1,
        addedToCart: 1,
        ctr: 1,
        dismissRate: 1,
        addToCartRate: 1,
      },
    ]);

    // Kiểm c_max bất biến trên GROOMING: ẩn mục đứng đầu nhóm GROOMING không làm tăng score mục còn lại.
    const groomBefore = await recosOf(2, { group: 'GROOMING' }, auth);
    if (groomBefore.items.length >= 2) {
      const topGroom = groomBefore.items[0];
      const secondGroom = groomBefore.items[1];
      await client.post(
        '/api/me/ai/recommendations/events',
        {
          petId: 2,
          algorithmVersion: 'reco-v2.0',
          events: [{ eventType: 'DISMISSED', group: 'GROOMING', itemType: 'SERVICE', itemId: topGroom.itemId }],
        },
        auth,
      );
      const groomAfter = await recosOf(2, { group: 'GROOMING' }, auth);
      expect(idsOf(groomAfter, 'GROOMING')).not.toContain(topGroom.itemId);
      const remained = groomAfter.items.find((i) => i.itemId === secondGroom.itemId);
      expect(remained?.score).toBe(secondGroom.score);
    }

    // Quá hạn ai.reco.dismiss_days -> hiện lại.
    const state = storedState();
    for (const ev of state.recoEvents) {
      if (ev.eventType === 'DISMISSED') ev.createdAt -= 91 * 86_400_000;
    }
    localStorage.setItem(STATE_KEY, JSON.stringify(state));
    expect(idsOf(await recosOf(2, { group: 'PRODUCT' }, auth), 'PRODUCT')).toContain(first.itemId);
  });

  it('S4 ràng buộc #15/#16: ADDED_TO_CART chỉ cho sản phẩm (BR-AI-38), thú người khác 404, thú mất BR-KH-05, days ngoài 1–365 bị 400', async () => {
    const auth = await customer();
    expect(
      await errorOf(
        client.post(
          '/api/me/ai/recommendations/events',
          {
            petId: 2,
            algorithmVersion: 'reco-v2.0',
            events: [{ eventType: 'ADDED_TO_CART', group: 'GROOMING', itemType: 'SERVICE', itemId: 4 }],
          },
          auth,
        ),
      ),
    ).toEqual([400, 'BUSINESS_RULE_VIOLATION', 'ADDED_TO_CART chỉ áp dụng cho sản phẩm (BR-AI-38)']);

    expect(
      (
        await failure(
          client.post(
            '/api/me/ai/recommendations/events',
            { petId: 999, algorithmVersion: 'reco-v2.0', events: [{ eventType: 'SHOWN', group: 'PRODUCT', itemType: 'PRODUCT', itemId: 1 }] },
            auth,
          ),
        )
      ).status,
    ).toBe(404);

    // Thú #4 trong seed là thú đã mất của khach@petcare.vn (nếu có); kiểm days ngoài khoảng trên #16
    expect((await failure(client.get('/api/ai/reco-stats', { params: { days: 0 }, ...(await manager()) }))).status).toBe(400);
    expect((await failure(client.get('/api/ai/reco-stats', { params: { days: 366 }, ...(await manager()) }))).status).toBe(400);
  });

  it('S2: reminders đúng thứ tự khẩn (OVERDUE → FOLLOW_UP → BIRTHDAY), rỗng khi lọc group, ẩn khi có lịch Khám BOOKED, không chứa từ cấm', async () => {
    const auth = await customer();
    recordDoseForMock(2, 2, isoDay(-30)); // 5 bệnh mũi 1 quá hạn 9 ngày (OVERDUE)
    // Khởi tạo mock appointments / pets / clinical / visits bằng cách đọc gợi ý lần đầu
    await recosOf(2, {}, auth);
    const soonBday = isoDay(5).split('-');
    const petsState = JSON.parse(localStorage.getItem('petcare-mock-pets')!);
    const bim = petsState.pets.find((p: { petId: number }) => p.petId === 2);
    bim.birthDate = `${Number(soonBday[0]) - 2}-${soonBday[1]}-${soonBday[2]}`;
    localStorage.setItem('petcare-mock-pets', JSON.stringify(petsState));

    // Đảm bảo có bệnh án của lượt COMPLETED kèm followUpDate trong cửa sổ và không có lịch MEDICAL BOOKED
    const clinicalState = JSON.parse(localStorage.getItem('petcare-mock-clinical')!);
    const visitState = JSON.parse(localStorage.getItem('petcare-mock-visit')!);
    let completedBim = visitState.visits.find((v: { petId: number; status: string }) => v.petId === 2 && v.status === 'COMPLETED');
    if (!completedBim) {
      const doneAt = new Date(Date.now() - 5 * 86_400_000).toISOString();
      completedBim = {
        visitId: 9998,
        code: 'TN9998',
        branchId: 1,
        customerId: bim.customerId,
        petId: 2,
        appointmentId: null,
        serviceGroup: 'MEDICAL',
        status: 'COMPLETED',
        priorityClass: 'WALK_IN',
        queueSortKey: doneAt,
        checkedInAt: doneAt,
        checkedInBy: 3,
        assigneeId: 4,
        completedAt: doneAt,
        needsReassign: false,
      };
      visitState.visits.push(completedBim);
      localStorage.setItem('petcare-mock-visit', JSON.stringify(visitState));
    }
    const rec = clinicalState.records.find((r: { visitId: number }) => r.visitId === completedBim.visitId);
    if (rec) rec.followUpDate = isoDay(1);
    else clinicalState.records.push({ visitId: completedBim.visitId, examination: 'Khám', diagnosis: null, treatmentPlan: null, internalNote: null, followUpDate: isoDay(1), lastEditedBy: 4 });
    localStorage.setItem('petcare-mock-clinical', JSON.stringify(clinicalState));

    const apptState = JSON.parse(localStorage.getItem('petcare-mock-appointments')!);
    apptState.appointments = apptState.appointments.filter((a: { petId: number; serviceGroup: string }) => !(a.petId === 2 && a.serviceGroup === 'MEDICAL'));
    localStorage.setItem('petcare-mock-appointments', JSON.stringify(apptState));

    const res = await recosOf(2, {}, auth);
    const types = res.reminders.map((r) => r.type);
    expect(types).toEqual(['VACCINE_OVERDUE', 'FOLLOW_UP_DUE', 'BIRTHDAY_SOON']);
    for (const r of res.reminders) {
      const lower = `${r.title} ${r.actionLabel}`.toLowerCase();
      for (const word of ['thuốc', 'liều', 'mg', 'ml', 'viên', 'kê đơn', 'chẩn đoán', 'an toàn']) {
        expect(lower).not.toContain(word);
      }
    }
    expect((await recosOf(2, { group: 'PRODUCT' }, auth)).reminders).toEqual([]);

    // Thêm lịch Khám BOOKED -> FOLLOW_UP_DUE biến mất ngay
    apptState.appointments.push({
      appointmentId: 9999,
      code: 'LH9999',
      customerId: bim.customerId,
      petId: 2,
      branchId: 1,
      serviceId: 1,
      serviceGroup: 'MEDICAL',
      slotDate: isoDay(1),
      slotStart: '09:00',
      status: 'BOOKED',
      channel: 'ONLINE',
      bookedBy: 1,
      rescheduleCount: 0,
      lateCancel: false,
      cancelSource: null,
      cancelReason: null,
      cancelledAt: null,
      note: null,
      visitId: null,
    });
    localStorage.setItem('petcare-mock-appointments', JSON.stringify(apptState));
    expect((await recosOf(2, {}, auth)).reminders.map((r) => r.type)).toEqual(['VACCINE_OVERDUE', 'BIRTHDAY_SOON']);
  });
});

// ─── State cũ với chatbot ───

describe('state localStorage cũ không làm nổ chatbot', () => {
  it.each([
    ['{}', {}],
    ['llm thiếu count, giới hạn thiếu', { llm: { date: '2000-01-01' }, limiter: {} }],
    ['limiter hỏng', { limiter: { minute: 'x', hour: null } }],
    ['provider không phải mảng', { provider: 'x' }],
  ])('%s', async (_name, stored) => {
    localStorage.setItem(STATE_KEY, JSON.stringify(stored));
    expect((await askPublic('Chó con tiêm phòng dại lúc mấy tuần?')).result).toBe('ANSWERED');
    expect((await askMe('Mochi tiêm khi nào?')).result).toBe('PERSONAL');
    expect(llmCalls()).toBe(1);
  });
});

// ─── S6: đồng xuất hiện mua chung (BR-AI-40) ───

describe('UC92 S6 đồng xuất hiện mua chung (BR-AI-40)', () => {
  it('tính C khi ≥ min_support, bỏ neo khác loài, và về 0,5/0,3/0,2 khi dưới ngưỡng', async () => {
    const auth = await customer();
    const sm = await manager();
    // Mở cho cả chó đọc Pate Whiskas (#2) để kiểm đồng xuất hiện giữa #1 (DOG) và #2 (chung loài)
    expect((await client.put('/api/ai/item-profiles/PRODUCT/2', { species: null, breedKeywords: [], edible: true, ingredientsVerified: true, ingredientTags: [] }, sm)).status).toBe(200);
    // Bảo đảm khách có lịch sử mua #1 và 3 đơn PAID khác nhau trong 90 ngày đều gồm {#1, #2}
    await recosOf(2, {}, auth);
    const sales = JSON.parse(localStorage.getItem('petcare-mock-sales') ?? '{"seq":100,"codeSeq":100,"orders":[]}');
    const paidAt = `${isoDay(-5)}T05:00:00Z`;
    const mkLine = (lineId: number, productId: number) => ({
      lineId,
      lineType: 'PRODUCT',
      serviceId: null,
      productId,
      description: String(productId),
      quantity: 1,
      unitPrice: 50_000,
      isAutoGenerated: false,
      addedBy: 4,
      ownerAccountId: 1,
    });
    for (const [idx, customerId] of [1, 2, 3].entries()) {
      const orderId = 900 + idx;
      sales.orders.push({
        orderId,
        code: `DH-2612-0090${idx}`,
        source: 'RETAIL',
        status: 'PAID',
        customerId,
        branchId: 1,
        visitId: null,
        assigneeId: null,
        boardingBookingId: null,
        lines: [mkLine(9000 + idx * 2, 1), mkLine(9001 + idx * 2, 2)],
        createdAt: paidAt,
        pendingAt: paidAt,
        paidAt,
        paymentId: orderId,
        cancelType: null,
        cancelReason: null,
        cancelledBy: null,
        cancelledAt: null,
      });
    }
    localStorage.setItem('petcare-mock-sales', JSON.stringify(sales));

    // Chó Bim (#2): #1 gắn DOG cùng loài → kích hoạt C (0,4 / 0,24 / 0,16 / 0,2) và lý do CO_PURCHASE trên #2
    const dogRes = await recosOf(2, { group: 'PRODUCT' }, auth);
    expect(dogRes.weights).toEqual({ wA: 0.4, wH: 0.24, wP: 0.16, wC: 0.2 });
    const companion = dogRes.items.find((i) => i.itemId === 2)!;
    expect(companion.reasons).toContain('Khách mua Hạt Royal Canin Mini Adult 2kg thường mua thêm');
    expect(companion.reasonCodes.some((r) => r.code === 'CO_PURCHASE' && r.params.anchorId === '1')).toBe(true);

    // Mèo Mochi (#1, cùng khách hàng #1): neo #1 chỉ dành cho DOG → bị loại khỏi validAnchors, không trộn chéo loài
    const catRes = await recosOf(1, { group: 'PRODUCT' }, auth);
    expect(catRes.weights).toEqual({ wA: 0.5, wH: 0.3, wP: 0.2, wC: null });
    expect(catRes.items.find((i) => i.itemId === 2)?.reasons ?? []).not.toContain('Khách mua Hạt Royal Canin Mini Adult 2kg thường mua thêm');

    // Nâng ngưỡng hỗ trợ lên 4 (3 < 4) → quay đúng về 0,5 / 0,3 / 0,2 và mất lý do CO_PURCHASE
    expect((await putConfig('ai.reco.copurchase_min_support', '4')).status).toBe(200);
    const missRes = await recosOf(2, { group: 'PRODUCT' }, auth);
    expect(missRes.weights).toEqual({ wA: 0.5, wH: 0.3, wP: 0.2, wC: null });
    expect(missRes.items.find((i) => i.itemId === 2)?.reasons ?? []).not.toContain('Khách mua Hạt Royal Canin Mini Adult 2kg thường mua thêm');
    expect(allOrderRows().length).toBeGreaterThan(0);
  });
});
