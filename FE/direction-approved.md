# Huong thiet kế đã chốt — trang Auth

**Ngày:** 2026-09-16
**Phạm vi:** `/auth/login`, `/auth/register`

## Ba phương án đã trình

| | Phương án | File demo |
|---|---|---|
| A | Split Editorial — ảnh thật full-bleed trên slab tối + cột form cream | `design-demos/A-split-editorial.html` |
| B | Warm Squircle — lặp ngôn ngữ hero, mèo ló sau squircle trắng | `design-demos/B-warm-squircle.html` |
| C | Dark Concierge — nền `#382417` toàn màn, double-bezel "quầy lễ tân" | `design-demos/C-dark-concierge.html` |

## Người dùng chọn

> "theo phương án A đi. đăng nhập đăng kí giống nhau à?"

→ **Phương án A**, và 2 trang **phải khác nội dung** (chung khung, khác chất liệu).

## Quy tắc đã áp dụng

- Khung chung: `AuthShell.tsx` (grid `1.08fr / 1fr`, cột trái `sticky top-0 h-screen`).
- Primitive chung: `AuthField.tsx` (`AuthField`, `GoogleButton`, `SubmitButton`, `OrDivider`).
- Cột trái **khác nhau hoàn toàn** giữa 2 trang: ảnh / tag / headline / lead / footer.
  - Login → `maw-care-girl-kitten.jpg`, dải **3 số liệu** (2.500+ / 4.9 / 24-7) — lý do *quay lại*.
  - Register → `maw-care-girl-orange.jpg`, **3 lợi ích** có checkmark — lý do *tham gia*.
- Màu kế thừa homepage: `surface-1 #fdf6ec`, `surface-dark #382417`, `accent #a43324`, `accent-warm #cf5b47`.
- Font: Anton (`.font-bayon`) cho headline, Baloo 2 (`font-friendly`) cho tiêu đề form, Inter cho body.
- Motion: `cubic-bezier(0.32,0.72,0,1)`, focus ring `0 0 0 4px rgba(164,51,36,.10)`, nút `active:scale-[0.985]`.

## Còn thiếu

- Route `/auth/forgot` chưa tồn tại trong `App.tsx` — link "Quên mật khẩu?" hiện dẫn tới trang trắng.
- Route `/terms`, `/privacy` cũng chưa có.
- Submit vẫn là mock `setTimeout`, chưa nối `client.ts` (`/auth/login`, `/auth/register`).
