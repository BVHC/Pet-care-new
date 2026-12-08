// Đọc tệp .docx, .md, .html, .htm, .txt thành HTML sạch (khớp Safelist.relaxed + https-only của BE ArticleHtml.java) ngay trên trình duyệt.

export const ARTICLE_IMPORT_ACCEPT = '.docx,.md,.html,.htm,.txt';
export const ARTICLE_IMPORT_MAX_BYTES = 5 * 1024 * 1024;
const MAX_DOCX_ENTRY_BYTES = 10 * 1024 * 1024;
const ALLOWED_EXT = new Set(['docx', 'md', 'html', 'htm', 'txt']);
const HTTPS_ONLY = /^https:\/\/\S+$/i;

export interface ImportedArticle {
  html: string;
  titleHint?: string;
}

const escHtml = (s: string) =>
  s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

const escAttr = (s: string) => escHtml(s).replace(/"/g, '&quot;');

const normalizeText = (s: string) => s.replace(/^\uFEFF/, '').replace(/\r\n?/g, '\n');

const titleFromFileName = (name: string) =>
  name
    .replace(/\.[^.]+$/, '')
    .replace(/[-_]+/g, ' ')
    .trim();

async function readFileBytes(file: File): Promise<Uint8Array> {
  if (typeof file.arrayBuffer === 'function') {
    return new Uint8Array(await file.arrayBuffer());
  }
  const buffer = await new Promise<ArrayBuffer>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as ArrayBuffer);
    reader.onerror = () => reject(reader.error ?? new Error('Không đọc được tệp.'));
    reader.readAsArrayBuffer(file);
  });
  return new Uint8Array(buffer);
}

async function readFileText(file: File): Promise<string> {
  return new TextDecoder('utf-8').decode(await readFileBytes(file));
}

function importTxt(raw: string): ImportedArticle {
  const text = normalizeText(raw).trim();
  if (!text) throw new Error('Tệp không có nội dung để nạp.');
  const html = text
    .split(/\n{2,}/)
    .map((p) => p.trim())
    .filter(Boolean)
    .map((p) => `<p>${escHtml(p).replace(/\n/g, '<br />')}</p>`)
    .join('\n');
  return { html };
}

function renderInlineMarkdown(raw: string): string {
  const codes: string[] = [];
  let text = escHtml(raw).replace(/`([^`]+)`/g, (_m, code: string) => {
    const token = `\u0000CODE${codes.length}\u0000`;
    codes.push(`<code>${code}</code>`);
    return token;
  });

  text = text.replace(/!\[([^\]]*)\]\(([^()\s]*(?:\([^()\s]*\)[^()\s]*)*)\)/g, (_m, alt: string, url: string) => {
    const clean = url.replace(/&amp;/g, '&');
    if (!HTTPS_ONLY.test(clean)) return alt ? escHtml(alt) : '';
    return `<img src="${escAttr(clean)}" alt="${escAttr(alt)}" />`;
  });

  text = text.replace(/\[([^\]]+)\]\(([^()\s]*(?:\([^()\s]*\)[^()\s]*)*)\)/g, (_m, label: string, url: string) => {
    const clean = url.replace(/&amp;/g, '&');
    if (!HTTPS_ONLY.test(clean)) return label;
    return `<a href="${escAttr(clean)}">${label}</a>`;
  });

  text = text
    .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
    .replace(/__(.+?)__/g, '<strong>$1</strong>')
    .replace(/(^|[^*])\*([^*]+?)\*(?!\*)/g, '$1<em>$2</em>');

  return text.replace(/\u0000CODE(\d+)\u0000/g, (_m, idx: string) => codes[Number(idx)] ?? '');
}

function importMarkdown(raw: string): ImportedArticle {
  let text = normalizeText(raw);
  let titleHint: string | undefined;

  const fm = text.match(/^---\n([\s\S]*?)\n---\n?/);
  if (fm) {
    const t = fm[1].match(/^title:[ \t]*(.+?)[ \t]*$/m);
    if (t) titleHint = t[1].replace(/^["']|["']$/g, '').trim() || undefined;
    text = text.slice(fm[0].length);
  }

  const lines = text.split('\n');
  const out: string[] = [];
  let i = 0;

  while (i < lines.length) {
    const line = lines[i];
    if (!line.trim()) {
      i++;
      continue;
    }

    const fence = line.match(/^```/);
    if (fence) {
      i++;
      const codeLines: string[] = [];
      while (i < lines.length && !/^```/.test(lines[i])) {
        codeLines.push(lines[i]);
        i++;
      }
      if (i < lines.length) i++;
      out.push(`<pre><code>${escHtml(codeLines.join('\n'))}</code></pre>`);
      continue;
    }

    const heading = line.match(/^(#{1,6})[ \t]+(.+?)[ \t]*#*$/);
    if (heading) {
      const level = heading[1].length;
      const body = heading[2].trim();
      if (level === 1 && !titleHint) titleHint = body;
      out.push(`<h${level}>${renderInlineMarkdown(body)}</h${level}>`);
      i++;
      continue;
    }

    if (/^>[ \t]?/.test(line)) {
      const quoteLines: string[] = [];
      while (i < lines.length && /^>[ \t]?/.test(lines[i])) {
        quoteLines.push(lines[i].replace(/^>[ \t]?/, ''));
        i++;
      }
      out.push(`<blockquote><p>${renderInlineMarkdown(quoteLines.join(' ').trim())}</p></blockquote>`);
      continue;
    }

    if (/^[-*+][ \t]+/.test(line)) {
      const items: string[] = [];
      while (i < lines.length && /^[-*+][ \t]+/.test(lines[i])) {
        items.push(`<li>${renderInlineMarkdown(lines[i].replace(/^[-*+][ \t]+/, '').trim())}</li>`);
        i++;
      }
      out.push(`<ul>\n${items.join('\n')}\n</ul>`);
      continue;
    }

    if (/^\d+\.[ \t]+/.test(line)) {
      const items: string[] = [];
      while (i < lines.length && /^\d+\.[ \t]+/.test(lines[i])) {
        items.push(`<li>${renderInlineMarkdown(lines[i].replace(/^\d+\.[ \t]+/, '').trim())}</li>`);
        i++;
      }
      out.push(`<ol>\n${items.join('\n')}\n</ol>`);
      continue;
    }

    const para: string[] = [];
    while (
      i < lines.length &&
      lines[i].trim() &&
      !/^(#{1,6}[ \t]+|```|>[ \t]?|[-*+][ \t]+|\d+\.[ \t]+)/.test(lines[i])
    ) {
      para.push(lines[i].trim());
      i++;
    }
    if (para.length) out.push(`<p>${renderInlineMarkdown(para.join(' '))}</p>`);
  }

  return { html: out.join('\n'), titleHint };
}

function importHtml(raw: string): ImportedArticle {
  const doc = new DOMParser().parseFromString(normalizeText(raw), 'text/html');
  doc.querySelectorAll('script,style,noscript,iframe,object,embed').forEach((el) => el.remove());
  for (const el of Array.from(doc.body.querySelectorAll('*'))) {
    for (const attr of Array.from(el.attributes)) {
      const name = attr.name.toLowerCase();
      if (name.startsWith('on')) el.removeAttribute(attr.name);
    }
    if (el.tagName === 'A') {
      const href = el.getAttribute('href')?.trim() ?? '';
      if (!HTTPS_ONLY.test(href)) el.removeAttribute('href');
    }
    if (el.tagName === 'IMG') {
      const src = el.getAttribute('src')?.trim() ?? '';
      if (!HTTPS_ONLY.test(src)) el.remove();
    }
  }
  const h1 = doc.body.querySelector('h1')?.textContent?.trim();
  const docTitle = doc.title?.trim();
  const titleHint = h1 || docTitle || undefined;
  return { html: doc.body.innerHTML.trim(), titleHint };
}

// ---------------------------------------------------------------- ZIP + DOCX

const u16 = (b: Uint8Array, o: number) => b[o] | (b[o + 1] << 8);
const u32 = (b: Uint8Array, o: number) => (b[o] | (b[o + 1] << 8) | (b[o + 2] << 16) | (b[o + 3] << 24)) >>> 0;

interface ZipEntry {
  method: number;
  compSize: number;
  uncompSize: number;
  localOffset: number;
}

function parseZipDirectory(bytes: Uint8Array): Map<string, ZipEntry> {
  if (bytes.length < 22 || bytes[0] !== 0x50 || bytes[1] !== 0x4b || bytes[2] !== 0x03 || bytes[3] !== 0x04) {
    throw new Error('Tệp không phải tài liệu Word (.docx) hợp lệ.');
  }
  const minOff = Math.max(0, bytes.length - 65557);
  let eocd = -1;
  for (let i = bytes.length - 22; i >= minOff; i--) {
    if (bytes[i] === 0x50 && bytes[i + 1] === 0x4b && bytes[i + 2] === 0x05 && bytes[i + 3] === 0x06) {
      eocd = i;
      break;
    }
  }
  if (eocd < 0) throw new Error('Tệp Word (.docx) bị hỏng cấu trúc.');

  const total = u16(bytes, eocd + 10);
  const cdSize = u32(bytes, eocd + 12);
  let ptr = u32(bytes, eocd + 16);
  const cdEnd = ptr + cdSize;
  const dec = new TextDecoder('utf-8');
  const map = new Map<string, ZipEntry>();

  for (let idx = 0; idx < total && ptr + 46 <= cdEnd && ptr + 46 <= bytes.length; idx++) {
    if (u32(bytes, ptr) !== 0x02014b50) break;
    const method = u16(bytes, ptr + 10);
    const compSize = u32(bytes, ptr + 20);
    const uncompSize = u32(bytes, ptr + 24);
    const nameLen = u16(bytes, ptr + 28);
    const extraLen = u16(bytes, ptr + 30);
    const commentLen = u16(bytes, ptr + 32);
    const localOffset = u32(bytes, ptr + 42);
    const name = dec.decode(bytes.subarray(ptr + 46, ptr + 46 + nameLen));
    map.set(name, { method, compSize, uncompSize, localOffset });
    ptr += 46 + nameLen + extraLen + commentLen;
  }
  return map;
}

async function inflateRaw(slice: Uint8Array): Promise<Uint8Array> {
  if (typeof DecompressionStream === 'undefined') {
    throw new Error('Trình duyệt chưa hỗ trợ giải nén tệp Word (.docx).');
  }
  const stream = new ReadableStream<Uint8Array>({
    start(controller) {
      controller.enqueue(slice);
      controller.close();
    },
  }).pipeThrough(new DecompressionStream('deflate-raw') as unknown as ReadableWritablePair<Uint8Array, Uint8Array>);

  const reader = stream.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.byteLength;
    if (total > MAX_DOCX_ENTRY_BYTES) throw new Error('Nội dung tệp Word (.docx) vượt quá giới hạn cho phép.');
    chunks.push(value);
  }
  const out = new Uint8Array(total);
  let pos = 0;
  for (const c of chunks) {
    out.set(c, pos);
    pos += c.byteLength;
  }
  return out;
}

async function readZipEntryText(bytes: Uint8Array, entry: ZipEntry): Promise<string> {
  if (entry.uncompSize > MAX_DOCX_ENTRY_BYTES) {
    throw new Error('Nội dung tệp Word (.docx) vượt quá giới hạn cho phép.');
  }
  const off = entry.localOffset;
  if (off + 30 > bytes.length || u32(bytes, off) !== 0x04034b50) {
    throw new Error('Tệp Word (.docx) bị hỏng dữ liệu.');
  }
  const nameLen = u16(bytes, off + 26);
  const extraLen = u16(bytes, off + 28);
  const start = off + 30 + nameLen + extraLen;
  const end = start + entry.compSize;
  if (end > bytes.length) throw new Error('Tệp Word (.docx) bị cắt cụt.');
  const payload = bytes.subarray(start, end);

  let raw: Uint8Array;
  if (entry.method === 0) raw = payload;
  else if (entry.method === 8) raw = await inflateRaw(payload);
  else throw new Error('Định dạng nén trong tệp Word (.docx) chưa được hỗ trợ.');

  return new TextDecoder('utf-8').decode(raw);
}

const childElements = (el: Element) => Array.from(el.children);
const findChild = (el: Element, localName: string) => childElements(el).find((c) => c.localName === localName);
const attrVal = (el: Element, localName: string) => {
  for (const a of Array.from(el.attributes)) {
    if (a.localName === localName) return a.value;
  }
  return null;
};

function isToggleOn(rPr: Element | undefined, propName: string): boolean {
  const prop = rPr ? findChild(rPr, propName) : undefined;
  if (!prop) return false;
  const val = attrVal(prop, 'val');
  return val == null || (val !== '0' && val.toLowerCase() !== 'false' && val.toLowerCase() !== 'none');
}

function renderRun(r: Element): string {
  const rPr = findChild(r, 'rPr');
  let buf = '';
  for (const child of childElements(r)) {
    if (child.localName === 't') buf += escHtml(child.textContent ?? '');
    else if (child.localName === 'br') buf += '<br />';
    else if (child.localName === 'tab') buf += ' ';
  }
  if (!buf) return '';
  if (isToggleOn(rPr, 'u')) buf = `<u>${buf}</u>`;
  if (isToggleOn(rPr, 'i')) buf = `<em>${buf}</em>`;
  if (isToggleOn(rPr, 'b')) buf = `<strong>${buf}</strong>`;
  return buf;
}

function renderParagraphContent(p: Element, rels: Map<string, string>): { html: string; text: string; style: string; isList: boolean } {
  const pPr = findChild(p, 'pPr');
  const pStyle = pPr ? findChild(pPr, 'pStyle') : undefined;
  const style = (pStyle ? attrVal(pStyle, 'val') : null) ?? '';
  const isList = Boolean(pPr && findChild(pPr, 'numPr'));

  let html = '';
  for (const child of childElements(p)) {
    if (child.localName === 'r') {
      html += renderRun(child);
    } else if (child.localName === 'hyperlink') {
      const rId = attrVal(child, 'id') ?? '';
      const target = rels.get(rId) ?? '';
      let inner = '';
      for (const r of childElements(child)) {
        if (r.localName === 'r') inner += renderRun(r);
      }
      if (inner) {
        html += HTTPS_ONLY.test(target) ? `<a href="${escAttr(target)}">${inner}</a>` : inner;
      }
    }
  }
  const text = (p.textContent ?? '').trim();
  return { html: html.trim(), text, style, isList };
}

function headingTagForStyle(style: string): 'h2' | 'h3' | 'h4' | null {
  const s = style.toLowerCase();
  if (s === 'title' || s === 'heading1' || s === 'heading 1') return 'h2';
  if (s === 'heading2' || s === 'heading 2') return 'h2';
  if (s === 'heading3' || s === 'heading 3') return 'h3';
  if (/^heading ?[4-6]$/.test(s)) return 'h4';
  return null;
}

async function importDocx(file: File): Promise<ImportedArticle> {
  const bytes = await readFileBytes(file);
  const dir = parseZipDirectory(bytes);
  const docEntry = dir.get('word/document.xml');
  if (!docEntry) throw new Error('Không đọc được nội dung trong tệp Word (.docx).');

  const rels = new Map<string, string>();
  const relsEntry = dir.get('word/_rels/document.xml.rels');
  if (relsEntry) {
    const relXml = new DOMParser().parseFromString(await readZipEntryText(bytes, relsEntry), 'application/xml');
    for (const rel of Array.from(relXml.getElementsByTagName('*'))) {
      if (rel.localName !== 'Relationship') continue;
      const id = rel.getAttribute('Id');
      const target = rel.getAttribute('Target');
      if (id && target) rels.set(id, target);
    }
  }

  const docXml = new DOMParser().parseFromString(await readZipEntryText(bytes, docEntry), 'application/xml');
  const body = Array.from(docXml.getElementsByTagName('*')).find((el) => el.localName === 'body');
  if (!body) throw new Error('Không đọc được nội dung trong tệp Word (.docx).');

  const out: string[] = [];
  let listItems: string[] = [];
  let titleHint: string | undefined;

  const flushList = () => {
    if (!listItems.length) return;
    out.push(`<ul>\n${listItems.join('\n')}\n</ul>`);
    listItems = [];
  };

  for (const node of childElements(body)) {
    if (node.localName === 'p') {
      const { html, text, style, isList } = renderParagraphContent(node, rels);
      if (!html) {
        flushList();
        continue;
      }
      const tag = headingTagForStyle(style);
      if (tag) {
        flushList();
        if (!titleHint && (style.toLowerCase() === 'title' || style.toLowerCase().startsWith('heading1') || style.toLowerCase() === 'heading 1') && text) {
          titleHint = text;
        }
        out.push(`<${tag}>${html}</${tag}>`);
      } else if (isList) {
        listItems.push(`<li>${html}</li>`);
      } else {
        flushList();
        out.push(`<p>${html}</p>`);
      }
    } else if (node.localName === 'tbl') {
      flushList();
      const rows: string[] = [];
      for (const tr of childElements(node)) {
        if (tr.localName !== 'tr') continue;
        const cells: string[] = [];
        for (const tc of childElements(tr)) {
          if (tc.localName !== 'tc') continue;
          const cellParts = childElements(tc)
            .filter((c) => c.localName === 'p')
            .map((p) => renderParagraphContent(p, rels).html)
            .filter(Boolean);
          cells.push(`<td>${cellParts.join('<br />')}</td>`);
        }
        if (cells.length) rows.push(`<tr>${cells.join('')}</tr>`);
      }
      if (rows.length) out.push(`<table><tbody>\n${rows.join('\n')}\n</tbody></table>`);
    }
  }
  flushList();

  return { html: out.join('\n'), titleHint };
}

function hasVisibleContent(html: string): boolean {
  const doc = new DOMParser().parseFromString(html, 'text/html');
  return Boolean(doc.body.textContent?.trim() || doc.body.querySelector('img'));
}

export async function importArticleFile(file: File): Promise<ImportedArticle> {
  if (file.size === 0) throw new Error('Tệp rỗng.');
  if (file.size > ARTICLE_IMPORT_MAX_BYTES) throw new Error('Tệp quá lớn, tối đa 5 MB.');

  const dot = file.name.lastIndexOf('.');
  const ext = dot >= 0 ? file.name.slice(dot + 1).toLowerCase() : '';
  if (!ALLOWED_EXT.has(ext)) {
    throw new Error('Chỉ hỗ trợ tệp .docx, .md, .html, .htm hoặc .txt.');
  }

  let result: ImportedArticle;
  if (ext === 'docx') result = await importDocx(file);
  else if (ext === 'md') result = importMarkdown(await readFileText(file));
  else if (ext === 'html' || ext === 'htm') result = importHtml(await readFileText(file));
  else result = importTxt(await readFileText(file));

  if (!hasVisibleContent(result.html)) {
    throw new Error('Tệp không có nội dung để nạp.');
  }

  return {
    html: result.html,
    titleHint: result.titleHint || titleFromFileName(file.name) || undefined,
  };
}
