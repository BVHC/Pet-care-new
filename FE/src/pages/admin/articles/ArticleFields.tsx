import { useRef, useState, type ChangeEvent, type ReactNode } from 'react';
import { Eye, FileUp, Pencil } from 'lucide-react';
import { Field } from '../../../components/admin/form-ui';
import { ImageThumb, ImageUploadButton } from '../../../components/admin/ImageUploadButton';
import { Button } from '../../../components/ui/button';
import { Input } from '../../../components/ui/input';
import { ARTICLE_IMPORT_ACCEPT, importArticleFile, type ImportedArticle } from './article-import';
import { previewDocument } from './preview';

/** Ô nhập / tải ảnh bìa bài viết dùng chung cho `MyArticleEditor` và `ArticleEditor`. */
export function ArticleCoverField({
  value,
  error,
  maxLength = 500,
  onChange,
  onBusyChange,
}: {
  value: string;
  error?: string;
  maxLength?: number;
  onChange: (value: string) => void;
  onBusyChange?: (busy: boolean) => void;
}) {
  return (
    <Field label="Ảnh bìa" error={error} hint="Tải ảnh lên (tối đa 5 MB) hoặc dán đường dẫn https://…; tùy chọn.">
      {(id) => (
        <div className="flex flex-wrap items-center gap-2">
          <ImageThumb key={value.trim()} url={value.trim()} className="h-14 w-20" />
          <Input
            id={id}
            inputMode="url"
            placeholder="https://…"
            className="min-w-0 flex-1"
            value={value}
            maxLength={maxLength}
            onChange={(e) => onChange(e.target.value)}
          />
          <ImageUploadButton label="Tải ảnh bìa lên" onUploaded={([url]) => onChange(url)} onBusyChange={onBusyChange} />
        </div>
      )}
    </Field>
  );
}

interface PendingImport {
  fileName: string;
  result: ImportedArticle;
}

const FORMAT_ACTIONS = [
  { label: 'H2', title: 'Tiêu đề mục (H2)', before: '<h2>', after: '</h2>', fallback: 'Tiêu đề mục' },
  { label: 'H3', title: 'Tiêu đề phụ (H3)', before: '<h3>', after: '</h3>', fallback: 'Tiêu đề phụ' },
  { label: 'Đậm', title: 'In đậm', before: '<strong>', after: '</strong>', fallback: 'văn bản đậm' },
  { label: 'Nghiêng', title: 'In nghiêng', before: '<em>', after: '</em>', fallback: 'văn bản nghiêng' },
  { label: 'Trích dẫn', title: 'Trích dẫn', before: '<blockquote><p>', after: '</p></blockquote>', fallback: 'Trích dẫn' },
  { label: 'Liên kết', title: 'Chèn liên kết https', before: '<a href="https://">', after: '</a>', fallback: 'liên kết' },
] as const;

/** Khung soạn nội dung bài viết: thanh định dạng nhanh, chèn ảnh từ máy, nạp tệp .docx/.md/.html/.txt và xem trước an toàn. */
export function ArticleContentField({
  value,
  error,
  onChange,
  onTitleHint,
  onBusyChange,
  footer,
}: {
  value: string;
  error?: string;
  onChange: (next: string) => void;
  onTitleHint?: (title: string) => void;
  onBusyChange?: (busy: boolean) => void;
  footer?: ReactNode;
}) {
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);
  const [preview, setPreview] = useState(false);
  const [importing, setImporting] = useState(false);
  const [importNotice, setImportNotice] = useState<{ kind: 'info' | 'error'; text: string } | null>(null);
  const [pendingImport, setPendingImport] = useState<PendingImport | null>(null);

  const insertAtCursor = (snippet: string, selectStartOffset?: number, selectEndOffset?: number) => {
    const el = textareaRef.current;
    const start = el?.selectionStart ?? value.length;
    const end = el?.selectionEnd ?? value.length;
    const next = value.slice(0, start) + snippet + value.slice(end);
    onChange(next);
    requestAnimationFrame(() => {
      if (!textareaRef.current) return;
      textareaRef.current.focus();
      const s = selectStartOffset != null ? start + selectStartOffset : start + snippet.length;
      const e = selectEndOffset != null ? start + selectEndOffset : start + snippet.length;
      textareaRef.current.setSelectionRange(s, e);
    });
  };

  const wrapSelection = (before: string, after: string, fallback: string) => {
    const el = textareaRef.current;
    const start = el?.selectionStart ?? value.length;
    const end = el?.selectionEnd ?? value.length;
    const selected = value.slice(start, end) || fallback;
    const snippet = `${before}${selected}${after}`;
    insertAtCursor(snippet, before.length, before.length + selected.length);
  };

  const insertList = () => {
    const el = textareaRef.current;
    const start = el?.selectionStart ?? value.length;
    const end = el?.selectionEnd ?? value.length;
    const selected = value.slice(start, end).trim();
    const lines = selected ? selected.split(/\n+/).map((l) => l.trim()).filter(Boolean) : ['Mục 1', 'Mục 2'];
    const snippet = `<ul>\n${lines.map((l) => `  <li>${l}</li>`).join('\n')}\n</ul>`;
    insertAtCursor(snippet);
  };

  const insertImages = (urls: string[]) => {
    const snippet = urls.map((u) => `<p><img src="${u}" alt="" /></p>`).join('\n');
    const prefix = value && !value.endsWith('\n') ? '\n' : '';
    insertAtCursor(`${prefix}${snippet}\n`);
  };

  const applyImported = (mode: 'replace' | 'append', item: PendingImport) => {
    const next = mode === 'replace' || !value.trim() ? item.result.html : `${value.trimEnd()}\n${item.result.html}`;
    onChange(next);
    if (item.result.titleHint) onTitleHint?.(item.result.titleHint);
    setPendingImport(null);
    setPreview(false);
    setImportNotice({ kind: 'info', text: `Đã nạp nội dung từ “${item.fileName}”.` });
  };

  const onPickFile = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setImportNotice(null);
    setPendingImport(null);
    setImporting(true);
    try {
      const result = await importArticleFile(file);
      const item: PendingImport = { fileName: file.name, result };
      if (!value.trim()) {
        applyImported('replace', item);
      } else {
        setPendingImport(item);
      }
    } catch (err) {
      setImportNotice({ kind: 'error', text: err instanceof Error ? err.message : 'Không đọc được tệp nội dung.' });
    } finally {
      setImporting(false);
    }
  };

  return (
    <Field label="Nội dung (HTML)" error={error}>
      {(id) => (
        <div className="space-y-2">
          <div className="flex flex-wrap items-center gap-1.5">
            {FORMAT_ACTIONS.map((a) => (
              <Button
                key={a.label}
                type="button"
                size="sm"
                variant="outline"
                title={a.title}
                disabled={preview}
                onClick={() => wrapSelection(a.before, a.after, a.fallback)}
              >
                {a.label}
              </Button>
            ))}
            <Button type="button" size="sm" variant="outline" title="Danh sách gạch đầu dòng" disabled={preview} onClick={insertList}>
              Danh sách
            </Button>
            <ImageUploadButton label="Chèn ảnh" multiple limit={5} onUploaded={insertImages} onBusyChange={onBusyChange} />
            <input
              ref={fileInputRef}
              type="file"
              accept={ARTICLE_IMPORT_ACCEPT}
              className="hidden"
              aria-label="Tải tệp nội dung (chọn tệp)"
              onChange={onPickFile}
            />
            <Button type="button" size="sm" variant="outline" disabled={importing} onClick={() => fileInputRef.current?.click()}>
              <FileUp className="h-3.5 w-3.5" aria-hidden />
              {importing ? 'Đang đọc…' : 'Tải tệp nội dung'}
            </Button>
            <Button type="button" size="sm" variant="outline" className="ml-auto" onClick={() => setPreview((p) => !p)}>
              {preview ? <Pencil className="h-3.5 w-3.5" /> : <Eye className="h-3.5 w-3.5" />}
              {preview ? 'Tiếp tục soạn' : 'Xem trước'}
            </Button>
          </div>

          <p className="text-xs text-(--text-tertiary)">
            Hỗ trợ nạp tệp .docx, .md, .html, .txt hoặc chèn ảnh trực tiếp. Link và ảnh chỉ nhận https; thẻ không hợp lệ và script bị bỏ khi lưu.
          </p>

          {pendingImport && (
            <div role="status" className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
              <span>Bài đang có nội dung. Chọn cách nạp “{pendingImport.fileName}”:</span>
              <div className="flex flex-wrap gap-1.5">
                <Button type="button" size="sm" variant="outline" onClick={() => applyImported('replace', pendingImport)}>
                  Thay thế
                </Button>
                <Button type="button" size="sm" variant="outline" onClick={() => applyImported('append', pendingImport)}>
                  Chèn vào cuối
                </Button>
                <Button type="button" size="sm" variant="ghost" onClick={() => setPendingImport(null)}>
                  Hủy
                </Button>
              </div>
            </div>
          )}

          {importNotice && (
            <p role={importNotice.kind === 'error' ? 'alert' : 'status'} className={`text-xs ${importNotice.kind === 'error' ? 'text-red-600' : 'text-emerald-700'}`}>
              {importNotice.text}
            </p>
          )}

          <textarea
            ref={textareaRef}
            id={id}
            hidden={preview}
            className="input min-h-64 font-mono text-sm"
            rows={12}
            spellCheck={false}
            value={value}
            onChange={(e) => onChange(e.target.value)}
          />
          {preview && (
            <iframe title="Xem trước bài viết" sandbox="" srcDoc={previewDocument(value)} className="h-80 w-full rounded-lg border border-(--border-color) bg-white" />
          )}
          {footer}
        </div>
      )}
    </Field>
  );
}

/** Ảnh bìa xem trước trong dialog xem chi tiết / duyệt bài; ảnh lỗi thì ẩn gọn. */
export function ArticleCoverPreview({ url }: { url?: string | null }) {
  const [broken, setBroken] = useState(false);
  if (!url?.trim() || broken) return null;
  return <img src={url.trim()} alt="Ảnh bìa bài viết" onError={() => setBroken(true)} className="max-h-48 w-full rounded-lg border border-(--border-color) object-cover" />;
}

