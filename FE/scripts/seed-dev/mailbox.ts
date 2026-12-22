// Lấy mật khẩu tạm của nhân viên mới tạo. BE không bao giờ trả mật khẩu này trong response (BR-QT-02): nó chỉ nằm trong
// email mẫu STAFF_TEMP_PASSWORD (BE/src/main/resources/db/migration/V11__seed_staff_admin_templates.sql) do worker ST20 gửi,
// luồng HIGH, cron `*/5 * * * * *` (application.yml: app.jobs.notification-outbox.priority-cron), nên thư tới sau vài giây.
// Ở dev, SMTP là Mailpit (docker compose) và đọc thư qua HTTP API của Mailpit.

export interface TempPasswordSource {
  /** Chờ tới khi có thư mật khẩu tạm gửi cho `email`, trả mật khẩu. Ném lỗi nếu hết thời gian chờ. */
  waitForTempPassword(email: string): Promise<string>;
}

const escapeRegExp = (text: string) => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

/**
 * Đọc mật khẩu tạm từ nội dung thư (phần Text của Mailpit). Mẫu của V11:
 *
 *   Email đăng nhập: {email_dang_nhap}
 *   Mật khẩu tạm: {mat_khau_tam}
 *
 * Trả null nếu thư không phải mẫu này hoặc "Email đăng nhập" không đúng là `email` (Mailpit tìm `to:` theo chuỗi con,
 * nên thư của `thuan.ha@…` cũng có thể lọt vào kết quả tìm của `ha@…`). Mật khẩu do TemporaryPasswordGenerator sinh:
 * chỉ chữ và số ASCII, dài tối thiểu 12 ký tự (max(12, password.min_length)).
 */
export function parseTempPassword(text: string, email: string): string | null {
  // NFC cả hai phía (nội dung thư và mẫu so khớp): chữ có dấu có thể tới dạng tổ hợp (NFD) tùy bộ giải mã thư.
  const body = text.normalize('NFC').replace(/\r\n?/g, '\n');
  const login = new RegExp(`^Email đăng nhập:[ \\t]*${escapeRegExp(email.trim().toLowerCase())}[ \\t]*$`.normalize('NFC'), 'mi');
  if (!login.test(body)) return null;
  const password = new RegExp('^Mật khẩu tạm:[ \\t]*([A-Za-z0-9]{8,})[ \\t]*$'.normalize('NFC'), 'm').exec(body);
  return password ? password[1] : null;
}

export interface MailpitOptions {
  /** Mặc định `http://localhost:8025`. */
  baseUrl?: string;
  /**
   * Bỏ qua thư tới Mailpit trước mốc này (trừ 5 giây đệm): thư cũ của lần chạy trước có mật khẩu đã hết hiệu lực. Đồng hồ của
   * Mailpit (trong Docker) có thể lệch đồng hồ máy chạy seed, nên mốc được hiệu chỉnh theo header `Date` của chính Mailpit.
   */
  notBefore: Date;
  /** Mặc định 60 giây. */
  timeoutMs?: number;
  /** Mặc định 1 giây. */
  pollMs?: number;
}

interface MailpitSummary {
  ID: string;
  Created: string;
}

export class MailpitTempPasswordSource implements TempPasswordSource {
  private readonly baseUrl: string;
  private readonly timeoutMs: number;
  private readonly pollMs: number;
  private readonly notBefore: number;
  /** Đồng hồ Mailpit trừ đồng hồ máy này, đo từ header `Date` của lần gọi gần nhất (độ phân giải 1 giây). */
  private skewMs = 0;
  /** Số thư gửi cho địa chỉ đang chờ nhưng bị bỏ vì cũ hơn mốc, ở lần poll gần nhất. */
  private skippedOld = 0;

  constructor(options: MailpitOptions) {
    this.baseUrl = (options.baseUrl ?? 'http://localhost:8025').replace(/\/+$/, '');
    this.timeoutMs = options.timeoutMs ?? 60_000;
    this.pollMs = options.pollMs ?? 1_000;
    this.notBefore = options.notBefore.getTime() - 5_000;
  }

  async waitForTempPassword(email: string): Promise<string> {
    const deadline = Date.now() + this.timeoutMs;
    for (;;) {
      const found = await this.findOnce(email);
      if (found) return found;
      if (Date.now() >= deadline) {
        throw new Error(
          `Không thấy thư mật khẩu tạm gửi cho ${email} trong Mailpit (${this.baseUrl}) sau ${Math.round(this.timeoutMs / 1000)} giây. ` +
            'Kiểm tra: BE đang chạy; BE gửi thư tới Mailpit (MAIL_HOST=localhost, MAIL_PORT=1025 khi chạy mvn spring-boot:run); ' +
            'cron ST20 luồng HIGH không bị tắt (app.jobs.notification-outbox.priority-cron).' +
            (this.skippedOld > 0 ? ` Có ${this.skippedOld} thư gửi cho địa chỉ này nhưng cũ hơn lúc bắt đầu chạy nên bị bỏ qua: nếu là thư của lần chạy trước thì reset Mailpit (docker compose down -v).` : ''),
        );
      }
      await new Promise((resolve) => setTimeout(resolve, this.pollMs));
    }
  }

  private async findOnce(email: string): Promise<string | null> {
    const query = new URLSearchParams({ query: `to:${email}`, limit: '50' });
    const list = await this.getJson<{ messages?: MailpitSummary[] }>(`/api/v1/search?${query}`);
    const all = list.messages ?? [];
    const recent = all
      .filter((m) => Date.parse(m.Created) >= this.notBefore + this.skewMs)
      .sort((a, b) => Date.parse(b.Created) - Date.parse(a.Created));
    this.skippedOld = all.length - recent.length;
    for (const summary of recent) {
      const message = await this.getJson<{ Text?: string }>(`/api/v1/message/${encodeURIComponent(summary.ID)}`);
      // Mỗi lần gửi lại là một mật khẩu mới và mật khẩu cũ mất hiệu lực: lấy thư mới nhất khớp mẫu.
      const password = parseTempPassword(message.Text ?? '', email);
      if (password) return password;
    }
    return null;
  }

  private async getJson<T>(path: string): Promise<T> {
    let response: Response;
    try {
      response = await fetch(this.baseUrl + path);
    } catch (error) {
      // fetch của Node giấu nguyên nhân thật (ECONNREFUSED…) trong `cause`.
      const cause = (error as { cause?: { message?: string } }).cause;
      const reason = cause?.message ?? (error instanceof Error ? error.message : String(error));
      throw new Error(`Không kết nối được Mailpit tại ${this.baseUrl} (${reason}). Chạy: docker compose up -d mailpit`);
    }
    if (!response.ok) throw new Error(`Mailpit trả HTTP ${response.status} cho ${path}`);
    const serverDate = Date.parse(response.headers.get('date') ?? '');
    if (!Number.isNaN(serverDate)) this.skewMs = serverDate - Date.now();
    return (await response.json()) as T;
  }
}

/** Dùng cho dry run: trả ngay mật khẩu cố định (hoặc tính theo email). */
export class StubTempPasswordSource implements TempPasswordSource {
  constructor(private readonly password: string | ((email: string) => string)) {}

  async waitForTempPassword(email: string): Promise<string> {
    return typeof this.password === 'string' ? this.password : this.password(email);
  }
}
