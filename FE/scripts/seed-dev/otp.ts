// Lấy mã OTP đăng ký tài khoản khách (chỉ dùng cho `--with-feedback`). BE gửi OTP bằng email mẫu OTP_REGISTER (V3 / V4) qua worker ST20
// luồng HIGH (cron 5 giây); ở dev SMTP là Mailpit nên đọc thư qua HTTP API của Mailpit, như mailbox.ts đọc mật khẩu tạm của nhân viên.

export interface OtpSource {
  /** Chờ tới khi có thư OTP gửi cho `email` sau lúc bắt đầu chạy, trả mã. Ném lỗi nếu hết thời gian chờ. */
  waitForOtp(email: string): Promise<string>;
}

/** Mẫu OTP_REGISTER: "Mã xác thực đăng ký tài khoản Pet Care của bạn là: 482913". */
export function parseOtp(text: string): string | null {
  const body = text.normalize('NFC');
  return /(?:Mã xác thực|OTP)[^\n:]*:\s*(\d{4,8})\b/.exec(body)?.[1] ?? null;
}

export interface MailpitOtpOptions {
  baseUrl?: string;
  /** Bỏ qua thư tới trước mốc này (trừ 5 giây đệm). */
  notBefore: Date;
  timeoutMs?: number;
  pollMs?: number;
}

interface MailpitSummary {
  ID: string;
  Created: string;
}

export class MailpitOtpSource implements OtpSource {
  private readonly baseUrl: string;
  private readonly timeoutMs: number;
  private readonly pollMs: number;
  private readonly notBefore: number;
  private skewMs = 0;

  constructor(options: MailpitOtpOptions) {
    this.baseUrl = (options.baseUrl ?? 'http://localhost:8025').replace(/\/+$/, '');
    this.timeoutMs = options.timeoutMs ?? 60_000;
    this.pollMs = options.pollMs ?? 1_000;
    this.notBefore = options.notBefore.getTime() - 5_000;
  }

  async waitForOtp(email: string): Promise<string> {
    const deadline = Date.now() + this.timeoutMs;
    for (;;) {
      const found = await this.findOnce(email);
      if (found) return found;
      if (Date.now() >= deadline) {
        throw new Error(
          `Không thấy thư OTP gửi cho ${email} trong Mailpit (${this.baseUrl}) sau ${Math.round(this.timeoutMs / 1000)} giây. ` +
            'Kiểm tra BE gửi thư tới Mailpit (MAIL_HOST=localhost, MAIL_PORT=1025) và cron ST20 luồng HIGH không bị tắt.',
        );
      }
      await new Promise((resolve) => setTimeout(resolve, this.pollMs));
    }
  }

  private async findOnce(email: string): Promise<string | null> {
    const query = new URLSearchParams({ query: `to:${email}`, limit: '50' });
    const list = await this.getJson<{ messages?: MailpitSummary[] }>(`/api/v1/search?${query}`);
    const recent = (list.messages ?? [])
      .filter((m) => Date.parse(m.Created) >= this.notBefore + this.skewMs)
      .sort((a, b) => Date.parse(b.Created) - Date.parse(a.Created));
    for (const summary of recent) {
      const message = await this.getJson<{ Text?: string }>(`/api/v1/message/${encodeURIComponent(summary.ID)}`);
      const otp = parseOtp(message.Text ?? '');
      if (otp) return otp;
    }
    return null;
  }

  private async getJson<T>(path: string): Promise<T> {
    let response: Response;
    try {
      response = await fetch(this.baseUrl + path);
    } catch (error) {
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

/** Dùng cho test: trả ngay mã cố định. */
export class StubOtpSource implements OtpSource {
  constructor(private readonly code = '123456') {}

  async waitForOtp(): Promise<string> {
    return this.code;
  }
}
