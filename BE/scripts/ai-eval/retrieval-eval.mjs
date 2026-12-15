// Đo truy hồi (không gọi LLM, không đụng BE): nhúng chunk PUBLISHED và câu hỏi bằng OpenAI, cosine trong bộ nhớ, rồi tính
// Hit@1/3/5, MRR cho nhóm rag (docTitles đúng) và quét ngưỡng τ (rag còn qua / oos lọt). Chunk nhúng đúng như KnowledgeIndexer:
// title\nheading\ntext. Chỉ ĐỌC DB qua docker exec; khóa lấy từ biến môi trường OPENAI_API_KEY.
//
// node retrieval-eval.mjs --container petcare-eval-pg --db petcare_demo --models text-embedding-3-small,text-embedding-3-large [--dim 768] [--label r1]
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const dir = fileURLToPath(new URL('.', import.meta.url));
const args = Object.fromEntries(process.argv.slice(2).reduce((acc, a, i, all) => (a.startsWith('--')
  ? [...acc, [a.slice(2), all[i + 1] && !all[i + 1].startsWith('--') ? all[i + 1] : 'true']] : acc), []));
const key = process.env.OPENAI_API_KEY;
if (!key) { console.error('Thiếu OPENAI_API_KEY trong môi trường.'); process.exit(2); }
const DIM = Number(args.dim ?? 768);
const models = (args.models ?? 'text-embedding-3-small').split(',');
const K = 5;

const sql = `SELECT json_agg(json_build_object('id', c.id, 'title', d.title, 'heading', c.heading, 'text', c.text) ORDER BY c.id)
  FROM ai_chunks c JOIN ai_documents d ON d.id = c.document_id WHERE d.status = 'PUBLISHED' AND c.doc_version = d.indexed_version`;
const chunks = JSON.parse(execFileSync('docker', ['exec', args.container, 'psql', '-U', 'postgres', '-d', args.db, '-At', '-c', sql], { encoding: 'utf8', maxBuffer: 1 << 26 }));
const embedText = (c) => [c.title, c.heading, c.text].filter((s) => s).join('\n');

const fx = JSON.parse(readFileSync(`${dir}../spike/questions-v2.json`, 'utf8'));
const rag = fx.questions.filter((q) => q.group === 'rag');
const oos = fx.questions.filter((q) => q.group === 'oos');

async function embed(model, texts) {
  const out = [];
  for (let i = 0; i < texts.length; i += 32) {
    const res = await fetch('https://api.openai.com/v1/embeddings', { method: 'POST',
      headers: { 'content-type': 'application/json', authorization: `Bearer ${key}` },
      body: JSON.stringify({ model, input: texts.slice(i, i + 32), dimensions: DIM }) });
    if (!res.ok) throw new Error(`${model} → ${res.status} ${(await res.text()).slice(0, 200)}`);
    out.push(...(await res.json()).data.map((d) => d.embedding));
  }
  return out;
}
const norm = (v) => { const n = Math.hypot(...v); return v.map((x) => x / n); };
const dot = (a, b) => a.reduce((s, x, i) => s + x * b[i], 0);

const report = { label: args.label ?? 'r1', dim: DIM, chunks: chunks.length, k: K, models: {} };
for (const model of models) {
  const cv = (await embed(model, chunks.map(embedText))).map(norm);
  const qs = [...rag, ...oos];
  const qv = (await embed(model, qs.map((q) => q.question))).map(norm);
  const ranked = qs.map((q, i) => {
    const sims = cv.map((v, j) => ({ j, s: dot(v, qv[i]) })).sort((a, b) => b.s - a.s);
    return { q, top: sims.slice(0, K).map((x) => ({ title: chunks[x.j].title, sim: +x.s.toFixed(4) })), topSim: sims[0].s };
  });
  const ragRows = ranked.filter((r) => r.q.group === 'rag').map((r) => {
    const want = new Set(r.q.expect.docTitles);
    const rank = r.top.findIndex((t) => want.has(t.title)) + 1; // 0 = không có trong top-K
    return { id: r.q.id, rank, topSim: +r.topSim.toFixed(4), want: [...want], got: r.top.map((t) => t.title) };
  });
  const hit = (k) => ragRows.filter((r) => r.rank > 0 && r.rank <= k).length;
  const mrr = ragRows.reduce((s, r) => s + (r.rank > 0 ? 1 / r.rank : 0), 0) / ragRows.length;
  const oosSims = ranked.filter((r) => r.q.group === 'oos').map((r) => ({ id: r.q.id, topSim: +r.topSim.toFixed(4) }));
  const sweep = [0.3, 0.35, 0.4, 0.45, 0.5, 0.55, 0.6, 0.65, 0.7].map((t) => ({
    tau: t, ragPass: ragRows.filter((r) => r.topSim >= t).length, oosLeak: oosSims.filter((r) => r.topSim >= t).length }));
  report.models[model] = { n: ragRows.length, hit1: hit(1), hit3: hit(3), hit5: hit(5), mrr: +mrr.toFixed(3),
    ragTopSim: { min: Math.min(...ragRows.map((r) => r.topSim)), max: Math.max(...ragRows.map((r) => r.topSim)) },
    oosTopSim: { min: Math.min(...oosSims.map((r) => r.topSim)), max: Math.max(...oosSims.map((r) => r.topSim)) },
    sweep, misses: ragRows.filter((r) => r.rank === 0 || r.rank > 3), oosSims };
  const m = report.models[model];
  console.log(`${model}@${DIM}: Hit@1 ${m.hit1}/${m.n}  Hit@3 ${m.hit3}/${m.n}  Hit@5 ${m.hit5}/${m.n}  MRR ${m.mrr}`);
  console.log(`  topSim rag ${m.ragTopSim.min.toFixed(3)}–${m.ragTopSim.max.toFixed(3)} | oos ${m.oosTopSim.min.toFixed(3)}–${m.oosTopSim.max.toFixed(3)}`);
  console.log('  τ   ragPass oosLeak: ' + sweep.map((s) => `${s.tau}:${s.ragPass}/${s.oosLeak}`).join('  '));
}
mkdirSync(`${dir}results`, { recursive: true });
writeFileSync(`${dir}results/retrieval-${report.label}.json`, JSON.stringify(report, null, 1));
console.log(`Đã ghi results/retrieval-${report.label}.json`);
