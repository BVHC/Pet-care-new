# Pet Care — Hệ thống quản lý chuỗi dịch vụ & chăm sóc thú cưng

> **Cập nhật:** 2026-12-08 (`Flyway V74`)  
> **Stack:** Java 21 · Spring Boot 3.5 · PostgreSQL 17 (`pgvector`) · Redis 7 · React 18 + TypeScript + Vite + Tailwind CSS v4  
> **Repo:** https://github.com/BVHC/Pet-care-new

---

## Kiến trúc & Công nghệ

| Tầng | Công nghệ chính |
|---|---|
| **Backend (`BE/`)** | Java 21, Spring Boot 3.5, Spring Security JWT + DB Session, Spring Data JPA + JDBC, Flyway (`V74`), Transactional Outbox, `@Scheduled` jobs |
| **Database & Cache** | PostgreSQL 17 + `pgvector` (RAG embeddings), Redis 7 (rate limit + signed cache) |
| **Frontend (`FE/`)** | React 18, TypeScript, Vite 5, Tailwind CSS v4, TanStack Query, React Router, Playwright + Vitest |
| **Thanh toán & AI** | VNPay Sandbox IPN, COD, VietQR + SePay Webhook (HMAC-SHA256 / Apikey), Gemini LLM + Embedding (`pgvector`) |
| **Vận hành & Giám sát** | Docker Compose, `ngrok` (public callback/webhook tunnel), Mailpit (SMTP dev), Prometheus + Grafana |

---

## Cấu trúc thư mục

```text
Pet-care-new/
├── BE/                        # Spring Boot API (18 module nghiệp vụ + platform)
│   └── src/main/
│       ├── java/com/petcare/module/
│       │   ├── ai, appointment, boarding, branch, care, catalog,
│       │   ├── content, customer, fees, identity, inpatient, inventory,
│       │   ├── payment, report, sales, shop, visit, workforce
│       └── resources/db/migration/   # Flyway V1..V74
├── FE/                        # React + Vite web app + Vitest + mock API
├── docs/                      # Đặc tả nghiệp vụ, OpenAPI/Swagger, ADR, testcases, báo cáo
├── monitoring/                # Cấu hình Prometheus & dashboard Grafana
├── docker-compose.yml         # Stack đầy đủ (postgres, redis, mailpit, backend, frontend, ngrok, monitoring)
└── .env.example               # Mẫu biến môi trường gốc cho docker compose
```

---

## 7 Vai trò hệ thống

| Role | Phạm vi | Chức năng chính |
|---|---|---|
| `ADMIN` | Toàn hệ thống | Quản trị tài khoản nhân viên, khóa/mở khóa, cấu hình `[CFG]`, mẫu thông báo, audit log |
| `SUPER_MANAGER` | Toàn chuỗi | Chi nhánh, danh mục sản phẩm/dịch vụ, phí vận chuyển, báo cáo chuỗi, nội dung/bài viết, kho tri thức AI |
| `BRANCH_MANAGER` | Chi nhánh | Nhân sự & phân ca, giờ mở cửa/ngày nghỉ/quota, quản lý chuồng, đối soát ca thu ngân, báo cáo chi nhánh |
| `RECEPTIONIST` | Chi nhánh | Tiếp nhận & check-in, bán lẻ & thu tiền (ca thu ngân), đặt chỗ lưu trú, Care Task, xử lý đơn online & duyệt VietQR |
| `VET` | Chi nhánh | Hàng chờ khám, bệnh án SOAP, tiêm chủng, kê đơn, điều trị nội trú (nhập/xuất viện, y lệnh) |
| `CARETAKER` | Chi nhánh | Thực hiện dịch vụ thẩm mỹ, nhận/trả thú & nhật ký lưu trú, thực hiện y lệnh & chỉ số nội trú |
| `CUSTOMER` | Cá nhân | Đăng ký/OTP/Google OAuth, hồ sơ & thú cưng, đặt lịch, lưu trú, mua hàng online (VNPay / VietQR / COD), chatbot & gợi ý AI |

---

## Chạy nhanh bằng Docker Compose

### 1. Chuẩn bị `.env`
```bash
cp .env.example .env
# Điền khi cần: GEMINI_API_KEY, GOOGLE_CLIENT_ID, PAYMENT_*, VIETQR_*, SEPAY_WEBHOOK_API_KEY, NGROK_*
```

### 2. Build & khởi chạy toàn bộ stack
```bash
docker build -t pet-care-new-backend:latest ./BE
docker compose up -d --build frontend
docker compose up -d
```

### 3. Địa chỉ truy cập
- **Frontend Web:** `http://localhost:5173`
- **Backend API / Actuator:** `http://localhost:8081` (internal `8080`, management `9091`)
- **Mailpit (SMTP dev):** `http://localhost:8025`
- **Grafana / Prometheus:** `http://localhost:3001` / `http://localhost:9090`
- **ngrok Inspector:** `http://127.0.0.1:4040`

### 4. Chạy dev local (tách BE/FE)
```bash
# Hạ tầng nền
docker compose up -d postgres redis mailpit

# Backend (cổng theo SERVER_PORT, mặc định 8081)
cd BE
mvn spring-boot:run "-Dspring-boot.run.jvmArguments=-Duser.timezone=Asia/Ho_Chi_Minh"

# Frontend (VITE_API_URL=http://localhost:8081 trong FE/.env)
cd FE
npm install && npm run dev
```

---

## Kiểm thử & Hợp đồng API

```bash
# Backend unit tests
cd BE && mvn test

# Backend integration tests (cần Docker cho Testcontainers)
cd BE && mvn verify

# Frontend unit/component tests & build
cd FE && npm test -- --run && npm run build

# Sinh OpenAPI YAML/Markdown từ docs/api/generator
py docs/api/generator/generate.py
```

---

## Tài liệu tham khảo chính

- [docs/INDEX.md](docs/INDEX.md) — Mục lục tài liệu hệ thống
- [docs/time.md](docs/time.md) — Bảng theo dõi tiến độ task (`T1–T95`)
- [docs/api/INDEX.md](docs/api/INDEX.md) — Hợp đồng REST API (`*-v1`) & OpenAPI
- [docs/architecture/system-overview.md](docs/architecture/system-overview.md) — Tổng quan kiến trúc, DB & job định kỳ
- [docs/payment-gateway-setup.md](docs/payment-gateway-setup.md) — Thiết lập VNPay Sandbox & ngrok
- [docs/bao-cao/README.md](docs/bao-cao/README.md) — Tiến độ viết báo cáo đồ án tốt nghiệp
