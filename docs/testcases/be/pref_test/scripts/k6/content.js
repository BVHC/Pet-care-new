// content — scenarioes/content.md
import {
  scenario, api, think, pick, randInt, withinQuota, customer, staffToken, managerToken, IDS, PREF, vnToday,
  vnDateOffset,
} from './lib/pref.js';

const APIS = {
  'BV-01': ['GET', '/api/public/articles', 'read', [200]],
  'BV-02': ['GET', '/api/public/articles/{slug}', 'read', [200]],
  'BV-03': ['GET', '/api/public/article-categories', 'read', [200]],
  'BV-04': ['GET', '/api/public/pages/{key}', 'read', [200]],
  'BV-05': ['GET', '/api/public/articles/{slug}/comments', 'read', [200]],
  'BV-06': ['POST', '/api/me/articles/{articleId}/comments', 'write', [201]],
  'BV-07': ['POST', '/api/me/feedbacks', 'write', [201]],
  'BV-08': ['GET', '/api/me/feedbacks', 'read', [200]],
  'BV-09': ['GET', '/api/feedbacks', 'read', [200]],
};
const READERS = 450;
const MAX_COMMENTS = 8; // hạn mức hệ thống 10 / khách / giờ
const MAX_FEEDBACKS = 4; // hạn mức hệ thống 5 / khách / ngày
let comments = 0;
let feedbacks = 0;

/** 80 % vào 20 bài mới nhất (PREF.articles sắp mới nhất trước). */
const pickArticle = () => PREF.articles[Math.random() < 0.8 ? randInt(0, 19) : randInt(20, PREF.articles.length - 1)];

function readerFlow(ctx) {
  const { token } = customer(ctx.j + 1);
  const r = Math.random();
  if (ctx.iter === 0 || r < 0.7) {
    api('BV-04', { params: { key: r < 0.5 ? 'HOME_BANNER' : pick(['ABOUT', 'POLICY', 'FAQ']) } });
    think();
  }
  api('BV-03');
  api('BV-01', { query: { page: randInt(0, 4), size: 10 } });
  think();
  if (Math.random() < 0.3) {
    api('BV-01', { query: { page: 0, size: 10, categorySlug: pick(PREF.categorySlugs) } });
    think();
  }
  let article;
  for (let i = 0; i < 2; i++) {
    article = pickArticle();
    api('BV-02', { params: { slug: article.slug } });
    api('BV-05', { params: { slug: article.slug }, query: { page: 0, size: 20 } });
    think();
  }
  if (withinQuota(comments, MAX_COMMENTS, ctx.j / READERS)) {
    comments += 1; // đếm cả lần lỗi, để không bao giờ vượt hạn mức
    api('BV-06', { token, params: { articleId: article.id }, body: { content: 'Bài viết hữu ích, cảm ơn phòng khám đã chia sẻ.' } });
    think();
  }
  if (withinQuota(feedbacks, MAX_FEEDBACKS, ((ctx.j * 7) % READERS) / READERS)) {
    feedbacks += 1;
    const byBranch = Math.random() < 0.7;
    api('BV-07', {
      token,
      body: { topic: byBranch ? 'BRANCH_SERVICE' : 'WEBSITE', branchId: byBranch ? ctx.branch.id : null, rating: randInt(3, 5),
        content: 'Nhân viên tư vấn nhiệt tình, phòng khám sạch sẽ, chờ không lâu.' },
    });
    think();
    api('BV-08', { token });
    think();
  }
}

function managerFlow(ctx) {
  const token = ctx.k % 5 === 4 ? staffToken(PREF.superManager) : managerToken(ctx);
  const filters = [{}, {}, { topic: 'BRANCH_SERVICE' }, { from: vnDateOffset(-30), to: vnToday() }];
  api('BV-09', { token, query: { ...pick(filters), page: 0, size: 20 } });
  think();
}

const s = scenario({
  module: 'content', apis: APIS,
  flows: [{ name: 'doc-gia', vus: READERS, run: readerFlow }, { name: 'quan-ly', vus: 50, run: managerFlow }],
});
export const options = s.options;
export const setup = s.setup;
export const handleSummary = s.handleSummary;
export default s.run;
