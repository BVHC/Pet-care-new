// Phiên đăng nhập của một user ảo (ADR-0166 D16).
//
// Mỗi VU tự đăng nhập ở lượt đầu và giữ phiên riêng: refresh token chỉ dùng một lần, dùng lại token đã tiêu thì BE
// thu hồi cả phiên (ADR-0091), nên hai VU không được chia nhau một phiên. Login được gắn tag kind=auth và không tính vào
// thresholds đọc / ghi. Access token sống session.access_ttl_minutes (10 phút): còn dưới REFRESH_BEFORE_S thì gọi
// POST /api/auth/refresh; gặp 401 thì đăng nhập lại một lần.

import { req, data, must, PASSWORD } from './common.js';

const REFRESH_BEFORE_S = 120;

export class Session {
  constructor(email) {
    this.email = email;
    this.access = null;
    this.refresh = null;
    this.expiresAtMs = 0;
  }

  login() {
    const res = req('POST', '/api/auth/login', {
      body: { email: this.email, password: PASSWORD }, kind: 'auth', name: '/api/auth/login',
    });
    const d = must(res, [200], `login ${this.email}`);
    this.store(d);
  }

  store(d) {
    this.access = d.accessToken;
    this.refresh = d.refreshToken;
    this.expiresAtMs = Date.parse(d.accessTokenExpiresAt);
  }

  /** Token còn hạn để gửi request kế tiếp. */
  token() {
    if (!this.access) {
      this.login();
    } else if (this.expiresAtMs - Date.now() < REFRESH_BEFORE_S * 1000) {
      const res = req('POST', '/api/auth/refresh', {
        body: { refreshToken: this.refresh }, kind: 'auth', name: '/api/auth/refresh', expect: [200, 401],
      });
      if (res.status === 200) {
        this.store(data(res));
      } else {
        this.login();
      }
    }
    return this.access;
  }

  /** Gọi API bằng phiên này; 401 (phiên bị thu hồi / hết hạn) thì đăng nhập lại và gửi lại một lần. */
  call(method, path, opts = {}) {
    const res = req(method, path, { ...opts, token: this.token(), allow401: true });
    if (res.status !== 401) return res;
    this.login();
    return req(method, path, { ...opts, token: this.access });
  }
}

/** Phiên theo email, giữ suốt đời VU (biến module là riêng của từng VU trong k6). */
const sessions = {};

export function session(email) {
  if (!sessions[email]) sessions[email] = new Session(email);
  return sessions[email];
}
