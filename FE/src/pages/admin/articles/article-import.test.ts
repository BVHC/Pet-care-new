import { deflateRawSync } from 'node:zlib';
import { describe, expect, it } from 'vitest';
import { ARTICLE_IMPORT_MAX_BYTES, importArticleFile } from './article-import';

function makeFile(content: string | Uint8Array, name: string, type = 'text/plain') {
  const part = typeof content === 'string' ? content : Uint8Array.from(content);
  return new File([part], name, { type });
}

/** Dựng file ZIP chuẩn (hỗ trợ cả stored method 0 và deflate-raw method 8) để test đọc .docx không cần thư viện ngoài. */
function buildZip(entries: { name: string; data: string; compress?: boolean }[]): Uint8Array {
  const enc = new TextEncoder();
  const localParts: Uint8Array[] = [];
  const cdParts: Uint8Array[] = [];
  let offset = 0;

  for (const e of entries) {
    const nameBytes = enc.encode(e.name);
    const raw = enc.encode(e.data);
    const comp = e.compress ? new Uint8Array(deflateRawSync(raw)) : raw;
    const method = e.compress ? 8 : 0;

    const lh = new Uint8Array(30 + nameBytes.length);
    const lv = new DataView(lh.buffer);
    lv.setUint32(0, 0x04034b50, true);
    lv.setUint16(4, 20, true);
    lv.setUint16(8, method, true);
    lv.setUint32(18, comp.length, true);
    lv.setUint32(22, raw.length, true);
    lv.setUint16(26, nameBytes.length, true);
    lh.set(nameBytes, 30);

    localParts.push(lh, comp);

    const ch = new Uint8Array(46 + nameBytes.length);
    const cv = new DataView(ch.buffer);
    cv.setUint32(0, 0x02014b50, true);
    cv.setUint16(4, 20, true);
    cv.setUint16(6, 20, true);
    cv.setUint16(10, method, true);
    cv.setUint32(20, comp.length, true);
    cv.setUint32(24, raw.length, true);
    cv.setUint16(28, nameBytes.length, true);
    cv.setUint32(42, offset, true);
    ch.set(nameBytes, 46);
    cdParts.push(ch);

    offset += lh.length + comp.length;
  }

  const cdSize = cdParts.reduce((s, p) => s + p.length, 0);
  const eocd = new Uint8Array(22);
  const ev = new DataView(eocd.buffer);
  ev.setUint32(0, 0x06054b50, true);
  ev.setUint16(8, entries.length, true);
  ev.setUint16(10, entries.length, true);
  ev.setUint32(12, cdSize, true);
  ev.setUint32(16, offset, true);

  const total = offset + cdSize + eocd.length;
  const out = new Uint8Array(total);
  let p = 0;
  for (const part of [...localParts, ...cdParts, eocd]) {
    out.set(part, p);
    p += part.length;
  }
  return out;
}

const SAMPLE_DOCX_XML = `<?xml version="1.0" encoding="UTF-8"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <w:body>
    <w:p><w:pPr><w:pStyle w:val="Title"/></w:pPr><w:r><w:t>Chăm sóc mèo con</w:t></w:r></w:p>
    <w:p><w:pPr><w:pStyle w:val="Heading2"/></w:pPr><w:r><w:t>Dinh dưỡng</w:t></w:r></w:p>
    <w:p>
      <w:r><w:rPr><w:b/></w:rPr><w:t>Sữa ấm</w:t></w:r>
      <w:r><w:t> và </w:t></w:r>
      <w:r><w:rPr><w:i/></w:rPr><w:t>nước sạch</w:t></w:r>
      <w:hyperlink r:id="rId1"><w:r><w:t> xem thêm</w:t></w:r></w:hyperlink>
    </w:p>
    <w:p><w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr><w:r><w:t>Mục một</w:t></w:r></w:p>
    <w:p><w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr><w:r><w:t>Mục hai</w:t></w:r></w:p>
    <w:tbl><w:tr><w:tc><w:p><w:r><w:t>Tuần 1</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>4 bữa</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
  </w:body>
</w:document>`;

const SAMPLE_RELS_XML = `<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Target="https://petcare.vn/guide" TargetMode="External"/>
</Relationships>`;

describe('importArticleFile', () => {
  it('đọc tệp .txt nhiều đoạn và escape ký tự HTML', async () => {
    const file = makeFile('Dòng 1 <script>\nDòng 2\n\nĐoạn hai & hơn thế', 'huong-dan-cham-soc.txt');
    const res = await importArticleFile(file);
    expect(res.titleHint).toBe('huong dan cham soc');
    expect(res.html).toBe('<p>Dòng 1 &lt;script&gt;<br />Dòng 2</p>\n<p>Đoạn hai &amp; hơn thế</p>');
  });

  it('đọc tệp .md với frontmatter, heading, định dạng chữ, danh sách, ảnh/link https và bỏ link không an toàn', async () => {
    const md = [
      '---',
      'title: "Lịch tẩy giun"',
      '---',
      '',
      '## Chu kỳ tẩy',
      '',
      'Cho uống **đúng liều** *theo cân nặng* với `thuốc chuẩn`.',
      '',
      '- Tháng đầu: [tài liệu](https://petcare.vn/doc)',
      '- Cảnh báo: [bỏ qua](javascript:alert(1))',
      '',
      '![Ảnh minh họa](https://cdn.example.com/a.jpg)',
      '',
      '> Hỏi bác sĩ trước khi dùng.',
      '',
      '```',
      '10mg/kg',
      '```',
    ].join('\n');

    const res = await importArticleFile(makeFile(md, 'tay-giun.md', 'text/markdown'));
    expect(res.titleHint).toBe('Lịch tẩy giun');
    expect(res.html).toContain('<h2>Chu kỳ tẩy</h2>');
    expect(res.html).toContain('<strong>đúng liều</strong> <em>theo cân nặng</em> với <code>thuốc chuẩn</code>');
    expect(res.html).toContain('<ul>\n<li>Tháng đầu: <a href="https://petcare.vn/doc">tài liệu</a></li>');
    expect(res.html).toContain('<li>Cảnh báo: bỏ qua</li>');
    expect(res.html).not.toContain('javascript:');
    expect(res.html).toContain('<img src="https://cdn.example.com/a.jpg" alt="Ảnh minh họa" />');
    expect(res.html).toContain('<blockquote><p>Hỏi bác sĩ trước khi dùng.</p></blockquote>');
    expect(res.html).toContain('<pre><code>10mg/kg</code></pre>');
  });

  it('đọc tệp .html: bỏ script/style/event và giữ nội dung sạch + lấy h1 làm tiêu đề gợi ý', async () => {
    const html = '<html><body><h1>Khám tổng quát</h1><style>p{color:red}</style><p onclick="x()">Định kỳ 6 tháng</p><script>alert(1)</script><img src="http://bad.test/a.jpg"/></body></html>';
    const res = await importArticleFile(makeFile(html, 'kham.html', 'text/html'));
    expect(res.titleHint).toBe('Khám tổng quát');
    expect(res.html).toContain('<h1>Khám tổng quát</h1>');
    expect(res.html).toContain('<p>Định kỳ 6 tháng</p>');
    expect(res.html).not.toContain('<script');
    expect(res.html).not.toContain('<style');
    expect(res.html).not.toContain('onclick');
    expect(res.html).not.toContain('http://bad.test');
  });

  it('đọc tệp .docx không nén (method 0) thành HTML chuẩn', async () => {
    const zip = buildZip([
      { name: 'word/document.xml', data: SAMPLE_DOCX_XML, compress: false },
      { name: 'word/_rels/document.xml.rels', data: SAMPLE_RELS_XML, compress: false },
    ]);
    const res = await importArticleFile(makeFile(zip, 'meo-con.docx'));
    expect(res.titleHint).toBe('Chăm sóc mèo con');
    expect(res.html).toContain('<h2>Chăm sóc mèo con</h2>');
    expect(res.html).toContain('<h2>Dinh dưỡng</h2>');
    expect(res.html).toContain('<strong>Sữa ấm</strong> và <em>nước sạch</em><a href="https://petcare.vn/guide"> xem thêm</a>');
    expect(res.html).toContain('<ul>\n<li>Mục một</li>\n<li>Mục hai</li>\n</ul>');
    expect(res.html).toContain('<table><tbody>\n<tr><td>Tuần 1</td><td>4 bữa</td></tr>\n</tbody></table>');
  });

  it('đọc tệp .docx nén deflate-raw (method 8) thành HTML chuẩn', async () => {
    const zip = buildZip([
      { name: 'word/document.xml', data: SAMPLE_DOCX_XML, compress: true },
      { name: 'word/_rels/document.xml.rels', data: SAMPLE_RELS_XML, compress: true },
    ]);
    const res = await importArticleFile(makeFile(zip, 'meo-con-nen.docx'));
    expect(res.titleHint).toBe('Chăm sóc mèo con');
    expect(res.html).toContain('<strong>Sữa ấm</strong>');
    expect(res.html).toContain('<ul>\n<li>Mục một</li>\n<li>Mục hai</li>\n</ul>');
  });

  it('từ chối tệp rỗng, quá cỡ, sai định dạng hoặc docx giả mạo', async () => {
    await expect(importArticleFile(makeFile('', 'empty.txt'))).rejects.toThrow('Tệp rỗng.');

    const big = new File(['a'], 'big.txt', { type: 'text/plain' });
    Object.defineProperty(big, 'size', { value: ARTICLE_IMPORT_MAX_BYTES + 1 });
    await expect(importArticleFile(big)).rejects.toThrow('Tệp quá lớn, tối đa 5 MB.');

    await expect(importArticleFile(makeFile('abc', 'bad.pdf'))).rejects.toThrow('Chỉ hỗ trợ tệp .docx, .md, .html, .htm hoặc .txt.');
    await expect(importArticleFile(makeFile('not a zip', 'fake.docx'))).rejects.toThrow('Tệp không phải tài liệu Word (.docx) hợp lệ.');
  });
});

