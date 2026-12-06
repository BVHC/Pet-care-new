# CLAUDE.md

Guidance for Claude Code in this repository. Loaded every session, so it holds only **what is true across the whole system**. Detail lives in the files of the *Documentation map* — read them on demand, by section. Per-feature code map: `docs/architecture/system-overview.md` §3.2.

## Project

Pet Care — management system for a chain of pet clinics: exam / vaccination, grooming, boarding, counter sales, cashier, inventory, customer care. Monorepo: `BE/` (Java 21, Spring Boot 3.5, Maven, PostgreSQL 17 + pgvector + Flyway) and `FE/` (React 18 + Vite + TypeScript). Redis 7 backs the IP rate limiter of the public identity / AI endpoints (ADR-0100, 0110) and the cache of the public API + session lookup (ADR-0173); SMTP is used by the notification worker (dev: Mailpit); the AI subsystem calls Gemini over HTTPS (`GEMINI_API_KEY`). Docs are Vietnamese; code and identifiers are English.

Team: **BE-1** (branch `manh`) = identity, appointment, visit, care · **BE-2** (branch `dung`) = branch, customer, catalog, sales, inventory, boarding, content, report, payment, shop · **FE-1** (Hiến) = all UI + the AI subsystem (module `ai`). PRs go to `dev`; `main` is the default branch. Phase 1 (05–30/10/2026, tier 1–2) is done; **phase 2 (tier 3 + AI) runs Nov–Dec** and was approved at T54 (5/11/2026).

## Business in one page (spec v16)

**Actors:** A01 GUEST · A02 CUSTOMER · A03 ADMIN (technical only: SUPER_MANAGER accounts, lock / unlock, [CFG], templates, audit) · A04 SUPER_MANAGER (whole chain) · A05 BRANCH_MANAGER, A06 RECEPTIONIST (also cashier), A07 VET, A08 CARETAKER — each of A05–A08 belongs to exactly one branch.

**Main flow:** book appointment (LH) → check-in creates a **Visit** + opens an **Order** with one auto line (TN) → exam / vaccination / grooming (KB) → Visit completed → Order `PENDING` → cashier collects in an open shift (TG) → stock deducted FEFO (KO) → vaccination / follow-up reminders and Care Tasks (TB). Boarding (LT) runs in parallel and ends in a `BOARDING` Order that must be `PAID` before the pet is handed back.

**Cross-cutting principles (04 §Nguyên tắc):**
1. **Customer is the root, Account is optional.** Business data points to `customers`, never `accounts`; linking = setting `customers.account_id` (BR-TK-19).
2. **Identity = verified email only.** Phone is never unique. CCCD is never stored (BR-TK-01, 16, BR-KH-10).
3. **No hard delete** except where a rule allows it (BR-KH-06, BR-TK-08, 18, 19, BR-BV-02, BR-KB-03, BR-KB-04, BR-DG-05). The app deletes children itself (FKs are `RESTRICT`).
4. **Price snapshots:** an order line freezes its price when added; a boarding booking freezes its nightly rate.
5. **All stock is per lot.** Every quantity change writes a `stock_movements` row; FEFO never issues expired lots.
6. **Cross-aggregate consequences run in one transaction**, coordinated by the aggregate that emits the event (03 *Phụ lục*).
7. **Vaccines are counted by `VaccineType`**, not by brand.
8. **Only vaccinations recorded by the system are trusted.** External history is free text in the medical record.
9. **Branch scope** applies to data with `branch_id`. Customers, pets, catalogs and suppliers are chain-wide.
10. **[CFG] values apply only to work created after the change** (BR-QT-13): snapshot them into the row. Operational windows checked at run time (check-in window, NO_SHOW cutoff, reminder lead, login thresholds) apply from the next check (ADR-0057).

**Key cross-object chains (03 *Phụ lục*), each in one transaction:**

| Event | Consequences |
|---|---|
| Visit#1 check-in | Appointment → `CHECKED_IN`; Order (VISIT) `OPEN` + auto line |
| Visit#5 complete | Appointment → `COMPLETED`; Order → `PENDING`; medical record locked |
| Visit#6 cancel | Appointment → `CANCELLED` (not late); Order → `CANCELLED` |
| Vaccination recorded / deleted | FEFO deduct / restore to the same lot; vaccine order line added / removed; old Care Task cancelled |
| Order#8 paid | FEFO deduct; payment recorded in the shift |
| Pet deceased / owner transferred | `BOOKED` appointments and bookings → `CANCELLED` (not late); reminders / Care Tasks cancelled or moved |

**Scope tiers:** 1 = full, 2 = thin, 3 = specified at T54, being built in phase 2 (`docs/07`–`10`, `docs/api/*` phase-2 contracts). Phase-1 contracts and the list of tier-3 UC / ST are in `docs/INDEX.md`. Vietnamese enum values map to ASCII codes (erd §0, e.g. `TÁI_CHỦNG` → `VACCINE_DUE`, nhóm Khám/Tiêm → `MEDICAL`). Dropped in phase 2: complaints (ADR-0122), surgery (ADR-0125), home visit (ADR-0124 `bo-kham-tai-nha`) — their rule codes stay as gaps.

## Current state (2026-12-04)

Positions drift: check `git log` / `origin/dev` and the other dev's branch before relying on anything below (`origin/dung` stops at ADR-0071 / V21). History of a feature lives in its ADR and in `docs/architecture/system-overview.md` (§3.2 per feature, §4b per migration), not here.

<<<<<<< HEAD
<<<<<<< HEAD
**Next free numbers (shared across branches):** Flyway **V73** (in the repo: V1–V48, V50–V64, V66–V72; V49 spare, only by agreement with BE-2; the medical-record lock triggers of ADR-0153, written as V65, are not in the repo and must take the next free number when they land, since `outOfOrder` is off) · ADR **0169** · IT era **1976** (job without lower bound) / **2114** (future). `OpenApiContractParityIT` pins **252** operations. **87** [CFG] keys (`ConfigKey`).
=======
**Next free numbers (shared across branches):** Flyway **V69** (in the repo: V1–V48, V50–V64, V66–V68; V49 spare, only by agreement with BE-2; the medical-record lock triggers of ADR-0153, written as V65, are not in the repo and must take the next free number when they land, since `outOfOrder` is off) · ADR **0166** · IT era **1977** (job without lower bound) / **2113** (future). `OpenApiContractParityIT` pins **248** operations. **85** [CFG] keys (`ConfigKey`).
>>>>>>> c8f3c643 (fix: đóng công nợ D25 cài đặt thông báo)
=======
**Next free numbers (shared across branches):** Flyway **V73** (in the repo: V1–V48, V50–V64, V66–V68; V69–V72 are FE-1's AI migrations on `origin/dev`; V49 spare, only by agreement with BE-2; the medical-record lock triggers of ADR-0153, written as V65, are not in the repo and must take the next free number when they land, since `outOfOrder` is off) · ADR **0174** (0166–0171 are FE-1's AI ADRs on `origin/dev`; 0165 is used twice) · IT era **1977** (job without lower bound) / **2114** (future). `OpenApiContractParityIT` pins **248** operations. **85** [CFG] keys (`ConfigKey`).
>>>>>>> 12267c4f (test(perf): thêm bộ test tải k6 100/200/500 VU trên stack petcare-perf (ADR-0172))

**Tests baseline:** full run 2026-11-23 (`dev` @ `d466c4d` + PR #33 repair, isolated copy, ~50 min): 6803 unit + 3872 IT (284 classes), 0 red; later targeted runs green (identity 2026-11-24, payment / shop 2026-11-29). Known flaky in a full run: `AuditLogViewIT.queriesUseExpectedIndex` (D021), `ReminderScanIndexIT` (only inside the visit group). A full `mvn clean verify` gets killed by low host memory — run ITs in groups.

**Tier-3 placeholders (T55, still the rule):** an unbuilt cross-module interface is a `default` method that throws `UnsupportedOperationException` or a `*Placeholder` `@Component` with a `*Tier3PlaceholderTest`; when the real code lands, remove the `default` / delete the class + test; exactly one bean per interface. Remaining list: system-overview §3.3.

| Module | Owner | Built (detail: system-overview §3.2) | Missing |
|---|---|---|---|
| identity | BE-1 | identity-v1 #1–40 (#40 Google sign-in, ADR-0152, awaits BE-1), ST01, ST02, `StaffDirectoryApi`, `AccountContactApi` | D055 (refresh never run ≥ 25 min live) |
| care | BE-1 | care-v1 #1–8, ST20 outbox, `CareTask` FSM + `CareTaskApi`, ST19 | D050 (#9–10 dropped, ADR-0165) |
| appointment | BE-1 | appointment-v1 #1–9, ST03, ST05 | — |
| visit | BE-1 | visit-v1 #1–20, `VisitQueryApi`, `VaccinationQueryApi`, `PrescriptionApi`, `FollowUpApi`, `VisitApi`, ST04, ST18 | #21 (T28b); D046 |
| workforce | BE-1 | workforce-v1 #1–17, `StaffLeftBranchEvent` listener (ADR-0148–0150) | — |
| inpatient | BE-1 | inpatient-v1 #1–10, FSM #24 / #25, V63 (ADR-0149 inpatient file §1–42) | D064 (FE), D078–D082 |
| branch, catalog | BE-2 | branch-v1 #1–21, catalog-v1 #1–22 | Swagger (D026) |
| customer, inventory, sales, boarding, content | BE-2 | all v1 endpoints; ST05, ST08, ST13, ST15; online stock hold (`HELD`, ADR-0144 / 0145) | — |
| report | BE-2 | report-v1 #1–7 | — |
| fees | BE-2 | fees-v1 #1–2, ST09 | #3–4 material norms |
| shop | BE-2 | shop-v1 #1–18 (UC61, 62, 64, 65), ST10, ST12, real `OnlineOrderApi` (ADR-0159) | #10 / #13 / #19 dropped (ADR-0156) |
| payment | BE-2 (BE-1 wrote UC63) | payment-v1 #1–3 (VNPay pay / status / IPN), ST11 (ADR-0159, 0161); ST14 reconciliation, #4–6 and `querydr` dropped (ADR-0162, V68) | BE-2 confirmation; D089, D090 |
| ai | FE-1 | ai-v1 #1–14, FSM #13, ST22, ST23, `GeminiClient` | — |

Dropped in the spec but still in the schema: `surgeries` (V37) and enum `SURGERY` (V41) until a migration drops them (D063). Complaints are gone (V51, V55, ST24).

**Debts:** `docs/dept/INDEX.md` (gitignored — **FE-1 and BE-2 never see it**; what BE-2 needs goes into `docs/06-module-contracts.md` §6, what FE-1 needs into `docs/architecture/frontend-notes.md` "Nợ FE"). Open: D020 (deferred on purpose: thesis, revisit when `audit_logs` grows), D026, D046, D050, D051, D057, D058, D059 / D069 (ADR duplicates), D061, D063, D064, D065, D066–D068, D077, D078–D082, D083, D087, D088, D089. **Accepted trade-offs — do not "fix" unless asked:** D056 (Redis without password), D070 (shift-name race → 409), D072-h (`@NotBlank` lets Unicode whitespace through → 500 on two workforce DTOs), D073, D074, D075 (`page × size` over `int` → 500 outside workforce), D076, D090 (online-payment job limits, ADR-0161), D091 (online order stuck in `DELIVERY_FAILED` after the last redelivery, ADR-0163), D092 (online shipping fee not in revenue, ADR-0164).

Rule for every mock: it must be **no more lenient than the BE** and follow the contract's error order (`docs/api/00-method.md` §3.5, plus the per-feature order in its ADR).

## Commands

All Maven commands run from `BE/`; npm commands from `FE/`. **Docker Desktop must be running** for any `*IT` and `PetcareApplicationTests` (Testcontainers `pgvector/pgvector:pg17`: Postgres 17 + extension `vector`, ADR-0110).

```bash
cp .env.example .env                              # once (repo root): compose has no JWT_SECRET default
docker compose up -d postgres redis mailpit       # local deps; Mailpit SMTP :1025, UI http://localhost:8025
docker compose up -d --build                                  # whole stack incl. Prometheus :9090 / Grafana :3001 (no profile since 28/11, ADR-0155 §8, monitoring/README.md); low RAM: `docker compose stop prometheus grafana` (no exporters since ADR-0160: Postgres / Redis only via HikariCP / Lettuce metrics; one dashboard `petcare-overview`)
docker compose up -d --build postgres redis mailpit backend   # BE smoke test (8080); plain `--build` also builds `frontend`, which fails on TS errors in FE/src/test/seed-dev.dry-run.test.ts
powershell -File BE/scripts/perf/run.ps1 -Config C1 -Reset   # k6 load test 100 / 200 / 500 VU on a throwaway `petcare-perf` stack (ADR-0172, BE/scripts/perf/README.md)
python BE/scripts/smoke/t41_main_flow.py [--down]   # main-flow smoke on a throwaway `petcare-smoke` stack (docs/testcases/T41-be.md §10); not 23:00–24:00 VN

mvn clean compile -DskipTests
mvn spring-boot:run                               # port 8081 (SERVER_PORT)
mvn test                                          # Surefire: *Test / *Tests
mvn verify                                        # + Failsafe: *IT
mvn test -Dtest=SomeServiceTest#someMethod
mvn verify -Dit.test=SomeFlowIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false
mvn verify -Dit.test='com/petcare/module/<m>/**/*IT' -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false   # one module's ITs

npm ci && npm run dev                             # http://localhost:5173, /api proxied to VITE_API_URL or :8080
npm run build                                     # tsc && vite build
npm run lint                                      # eslint --max-warnings 0
npx tsc --noEmit                                  # no typecheck script
npm run test / npm run test:e2e                   # Vitest / Playwright
npx vitest run <file…> --maxWorkers=2             # targeted run (machine is RAM-limited, shared by parallel sessions); full suite only in the final QA pass, several times (flaky GSAP intervals)
SEED_API_URL=http://localhost:8082 ./node_modules/.bin/vite-node scripts/seed-dev/cli-phase2.ts   # phase-2 demo data (after create-admin.sql + cli.ts); `--check` dry-runs; `FE/scripts/` is gitignored; docs/be-fe-integration.md §2

python docs/api/generator/generate.py && node docs/api/check-contracts.mjs   # after editing an API contract
git grep -n '^<<<<<<< \|^>>>>>>> '                # after every rebase / merge (see Gotchas)
```

Surefire and Failsafe pin `-Duser.timezone=Asia/Ho_Chi_Minh`; tests use real Flyway migrations with `ddl-auto=validate`. **AI config (env only, ADR-0109 / 0130 / 0170):** `GEMINI_API_KEY` (never in a file or log; blank ⇒ BE still starts, an AI call fails with `NO_KEY`), `AI_PROVIDER` (`gemini` | `openai` | `off`), `OPENAI_API_KEY`, `OPENAI_LLM_MODEL`, `OPENAI_EMBEDDING_MODEL` (ADR-0170), `AI_LLM_MODEL`, `AI_EMBEDDING_MODEL`, `AI_EMBEDDING_DIM` (768, fixed by `vector(768)`), `AI_INDEXING_ENABLED` (off in the `test` profile). AI spike scripts: `BE/scripts/spike/` (Node, not part of the build).

## Documentation map

Never invent a rule, transition, model, column or enum value. When something is missing, record it as an assumption or TBD (ADR, debt file, or contract §E). Spec files: start at `docs/INDEX.md`, which maps every module to exact line ranges.

| Need | File |
|---|---|
| Business rules `BR-<MODULE>-<n>` — **priority 1** on conflict | `docs/02-business-rules.md` |
| State machines, numbered transitions (`Visit#5`) — priority 2 | `docs/03-state-machines.md` |
| Domain model (ROOT / PART / REF / LOG) — priority 3 | `docs/04-domain-model.md` |
| ERD (55 tables in v16; 82 in `SchemaMigrationIT.ERD_TABLES`: v16 + `pet_allergies` V69 + 4 AI + tier-3 BE-1 / BE-2 tables, minus complaints V51, returns V66, reconciliation V68), enum codes, decision log §13 — priority 4 | `docs/05-erd.md` |
| Actors, UC01–UC94, ST01–ST24 (must match the rules) | `docs/01-business-operations.md` |
| Phase 2 specs (approved T54): AI · BE-2 part · BE-1 part · T54 record + T57 screen inventory · payment sandbox guide | `docs/07-ai-subsystem.md` · `docs/08-tang3-be2-spec.md` · `docs/09-tang3-be1-spec.md` · `docs/10-t54-t57-checklists.md` · `docs/payment-gateway-setup.md` |
| BE ↔ BE contracts (`module/<m>/api`), who calls what, delivery dates; tier-3 interfaces §6b | `docs/06-module-contracts.md` |
| FE ↔ BE HTTP contracts (phase 1: 12 modules, 230 endpoints after ADR-0165; phase 2: 12 modules, 115 endpoints, built so far: `ai` #1–14, `workforce` #1–17, `shop` #1–18, `fees` #1–2; 347 in total by the yaml count of 2026-11-23) — **generated** from `docs/api/generator/m_<module>.py`, never hand-edit | `docs/api/*-v1.{md,yaml}` |
| What exists in code per feature (§3), placeholders (§3.3), migrations (§4b) | `docs/architecture/system-overview.md` |
| Which endpoints the BE has vs. which FE screens can be wired | `docs/be-fe-integration.md` |
| Why a technical decision was made (ADR list by area: `docs/INDEX.md` §5) | `docs/adr/INDEX.md` → `docs/adr/00nn-*.md` |
| Known code debt (gitignored, local only) | `docs/dept/INDEX.md` → `D<nnn>-*.md` |
| Task status / deadlines | `docs/time.md`, `docs/timeline_petcare_v15.xlsx` |
| Locking / transaction rules and lock orders · IT isolation registry · FE traps and mock rules (moved out of this file) | `docs/architecture/{concurrency-locking,testing-notes,frontend-notes}.md` |
| Backend conventions 01–10 (+ open TBDs) · manual FE test cases · task plans | `docs/convention/backend/` · `docs/testcases/` · `docs/plan/` |

Module codes: TK, QT, CN, CK, KH, SP, NS, LH, TN, KB, LT, BH, TG, KO, BV, DG, TB, BC, AI.

Open convention TBDs (don't decide silently — ask or write an ADR): command names when no Actor↔Command table exists; how "warn, don't block" rules return warnings (contracts assume a named field in `data`, e.g. `stockWarning`); locking for kennel capacity.

<<<<<<< HEAD
<<<<<<< HEAD
**ADRs** (`docs/adr/`, immutable once Accepted — supersede instead of editing; `docs/adr/INDEX.md` is the full list, one line each, by area in `docs/INDEX.md` §5). **Next free: 0172** (0171 = guard LLM check, V72, 0170 = OpenAI provider option, 0169 = ai reco co-purchase S6, 0168 = ai reco care reminders S2, 0167 = ai reco events & stats S4, 0166 = ai reco version & structured reasons S9, 0165 = pet allergies & reco safety filter S3, 0164 = online revenue excludes shipping fee, 0163 = UC65 / FSM #14 alignment, 0162 = drop ST14 reconciliation, 0161 = ST11 / ST10 for online payment, 0160 = BE-only monitoring, all Proposed). Reserved: 0118–0120 (BE-2), 0126–0128 (renumbering). **Numbers used twice:** 0088, 0122, 0123, 0124, 0148, 0149 (D083); 0131 / 0132 stay with BE-1 because the comments of V51 / V54 / V55 cite them (checksum). Renumbering is each owner's job: add a **Đánh số lại** line to both files and fix every reference.
=======
**ADRs** (`docs/adr/`, immutable once Accepted — supersede instead of editing; `docs/adr/INDEX.md` is the full list, one line each, by area in `docs/INDEX.md` §5). **Next free: 0166** (0165 = drop notification settings, 0164 = online revenue excludes shipping fee, 0163 = UC65 / FSM #14 alignment, 0162 = drop ST14 reconciliation, 0161 = ST11 / ST10 for online payment, 0160 = BE-only monitoring, all Proposed). Reserved: 0118–0120 (BE-2), 0126–0128 (renumbering). **Numbers used twice:** 0088, 0122, 0123, 0124, 0148, 0149 (D083); 0131 / 0132 stay with BE-1 because the comments of V51 / V54 / V55 cite them (checksum). Renumbering is each owner's job: add a **Đánh số lại** line to both files and fix every reference.
>>>>>>> c8f3c643 (fix: đóng công nợ D25 cài đặt thông báo)
=======
**ADRs** (`docs/adr/`, immutable once Accepted — supersede instead of editing; `docs/adr/INDEX.md` is the full list, one line each, by area in `docs/INDEX.md` §5). **Next free: 0174** (0173 = Redis cache, 0172 = k6 performance test, 0165 = drop notification settings, 0164 = online revenue excludes shipping fee, 0163 = UC65 / FSM #14 alignment, 0162 = drop ST14 reconciliation, 0161 = ST11 / ST10 for online payment, 0160 = BE-only monitoring, all Proposed). Reserved: 0118–0120 (BE-2), 0126–0128 (renumbering). **Numbers used twice:** 0088, 0122, 0123, 0124, 0148, 0149 (D083); 0131 / 0132 stay with BE-1 because the comments of V51 / V54 / V55 cite them (checksum). Renumbering is each owner's job: add a **Đánh số lại** line to both files and fix every reference.
>>>>>>> 12267c4f (test(perf): thêm bộ test tải k6 100/200/500 VU trên stack petcare-perf (ADR-0172))

## Backend architecture

```
com.petcare/
├── platform/         # cross-cutting infra; must NOT import module/*
│                     # audit, cache, config, exception, fsm, model (envelopes), security, sequence
└── module/<m>/       # api/ controller/ service/ repository/ entity/ dto/ mapper/ [fsm/] [exception/] [job/] [listener/]
```

Modules: identity, care, appointment, visit, workforce (BE-1; #1–17 built), inpatient (BE-1; #1–#10 built) · branch, customer, catalog, sales, inventory, boarding, content, report, fees, shop, payment (BE-2; `fees` #1–2 and `shop` #1–18 are built; `payment` has `PaymentTransactionApi`, the pay / IPN controllers and ST11 (ST14 dropped, ADR-0162); `returns` was removed in ADR-0156) · ai (FE-1; also has `llm/`).

- **Module boundary:** a module imports only another module's `api/` package (interfaces, records, enums, events) — never its `entity`, `repository` or internal `service`. `ai` only reads other modules through `*QueryApi` (07 §11).
- **1–1 consequence** = interface call inside the caller's transaction (implementation `@Transactional(MANDATORY)`; the caller never catches its exceptions).
- **Fan-out consequence** = synchronous event (`ApplicationEventPublisher` + `@EventListener` in `module/<m>/listener/`, delegating to a `MANDATORY` service). Not `AFTER_COMMIT`, no `@Async`, no `REQUIRES_NEW`, no swallowed exceptions. A listener failure rolls back the publisher. Events: `AccountLockedEvent` / `AccountUnlockedEvent`, `BranchClinicCancellationEvent`, `PetDeceasedEvent`, `PetOwnerTransferredEvent`, `StaffLeftBranchEvent` (identity → workforce, BR-NS-09: published after the guards and the flush, listener never reads `BranchScope`) and `CustomerMergedEvent` (tier 3, no listener yet). **Two documented exceptions:** `ai` ST22 triggers indexing `AFTER_COMMIT` on a background thread (`AiIndexRequested`, ADR-0130), because embedding calls must not run inside a transaction; `care` sends OTP / temp-password e-mail right after commit (`PriorityEmailKickListener`, `@Async("mailKickExecutor")` + `AFTER_COMMIT`, ADR-0154) — the outbox row stays the source of truth and the 5 s HIGH job sweeps up. `@EnableAsync` lives in `platform/config/AsyncConfig`; every `@Async` names its executor and needs an ADR.
- **Unbuilt interface:** the owner commits a placeholder that throws `UnsupportedOperationException`, never a "safe" default — a `<Interface>Placeholder` `@Component`, or (T55b / T55c) a `default` method on the interface. Exactly one bean per interface; delete the placeholder (and its test) when the real one lands.
- **Request flow:** `Controller` (`@RequestMapping("/api/…")`, `@Valid`, `@PreAuthorize`, no logic, never sees a rule id) → `Service` (`@Transactional` spanning one use case, rules, `BranchScope`) → `[TransitionHandler]` → `Repository`. Entities never leave the service; MapStruct (`componentModel = "spring"`, `unmappedTargetPolicy = ERROR`); DTOs are records. Bean Validation runs before `@PreAuthorize`; every constraint carries a Vietnamese `message`.
- **Success envelope:** `ApiResponse<T>{data, message, code}` via `ok`, `created`, `accepted`; lists put `PageResponse<T>` inside `data`. A 204 is a `void` handler + `@ResponseStatus(NO_CONTENT)`.
- **Error envelope:** `ErrorResponse{success:false, errorCode, message, statusCode, timestamp, traceId}`, produced only by `GlobalExceptionHandler`:

  | Exception | Status |
  |---|---|
  | `BusinessRuleViolationException(ruleId, msg)` | 400 (appends ` (BR-…)` itself) |
  | `ResourceNotFoundException` | 404 |
  | `AccessDeniedScopeException` | 403 |
  | `InvalidStateTransitionException`, `ConcurrencyConflictException`, DB lock / constraint errors | 409 |
  | `TooManyRequestsException` | 429 |
  | `GoogleSignInUnavailableException` (identity; `ErrorCode.SERVICE_UNAVAILABLE`, `GOOGLE_CLIENT_ID` empty or Google JWKS unreachable, ADR-0152) | 503 |

  **No 422.** Subclass an exception only for ≥ 2 extra fields, a different status, or special retry semantics.
- **FSM:** enum + `{Entity}TransitionHandler extends StateMachineBase<S>`. `allowedTransitions()` is copied **exactly** from 03 (tier 3: from the specialist file) — never add an edge by inference. Rule guards run before `validateTransition()`. Article (BR-BV-02) and Feedback (BR-DG-04) are rule-only lifecycles. The account lock is the `is_locked` flag, independent of `status`.
- **Error precedence:** 401 → 400 BR-TK-17 → 400 malformed / validation → 403 role → data authorization / 404. After that it is decided per feature in its ADR: staff admin puts 400 BR before 409 (ADR-0029); appointment puts 409 before any 400 (ADR-0049). Copy the neighbouring feature.

### Platform toolbox (reuse, don't re-create)

| Need | Use |
|---|---|
| Time | Inject `Clock` (`TimeConfig.BUSINESS_ZONE` = Asia/Ho_Chi_Minh): `Instant.now(clock)`, `LocalDate.now(clock)`. Never `now()` without the clock. `created_at` / `updated_at` come from the clock (`TimestampedEntity` / `CreatedAtEntity`, ADR-0015); bulk updates set `updated_at` themselves |
| Current user / scope | `BranchScope.current()` (accountId, role, branchId, `CHAIN` / `BRANCH` / `OWNER`), `resolve(branchId)` for lists, `check(branchId)` for a loaded row. CUSTOMER always gets 403 there: filter customer data by owner instead (ADR-0006). Only for data with `branch_id` |
| Auth | JWT HS256 carries only `sub`, `sid`, `jti`; the `sessions` row is re-checked on every request (read through the signed Redis cache when enabled, ADR-0173; every account / staff-profile / session write invalidates it after commit); role, branch and `mustChangePassword` come from the DB. Access token lives `session.access_ttl_minutes` [CFG] (10 min), capped by the 12 h session; `POST /auth/refresh` (public) swaps a one-use refresh token for a new pair (reuse of a spent token revokes the session). Staff are online ⇔ an unrevoked session has `access_expires_at > now` (BR-TN-06, ADR-0091). Public paths (`SecurityConfig.PUBLIC_PATHS`) are always anonymous. Open / revoke sessions with `SessionService` (`MANDATORY`). BR-TK-17 is enforced by `MustChangePasswordInterceptor` |
| [CFG] | `identity.api.SystemConfigApi.getInt/getDecimal/getBool/getTime(ConfigKey.X)`. A new key = new `ConfigKey` + seed migration; startup fails on a missing / invalid key or a broken cross-key pair (`ConfigConstraints`). Never hard-code a [CFG] number. `ai.*` keys have three segments and include the first DECIMAL keys |
| Audit (BR-QT-15/16) | `AuditRecorder.record(AuditEntry.of("ACTION").entity(t, id).before(..).after(..).reason(..))` inside the use-case tx. `recordIndependently` (REQUIRES_NEW) only for failures that must survive rollback, called **after** the rollback. Snapshots serialise to a JSON object; keys containing password / otp / token / secret / cccd / pin are rejected. `audit_logs` is insert-only at the app layer only (`@Immutable` entity, repository `save` only, GET-only controller): the DB triggers were dropped in V31 (ADR-0098) |
| Notifications | `care.api.NotificationApi.enqueue(NotificationRequest(templateCode, channel, accountId, email, payload, link))` in the same tx (outbox only). EMAIL needs a snapshotted email; IN_APP needs a non-`PENDING` account id. Recipients per BR-TB-02: reuse `appointment/service/AppointmentNoticeTargets` + `identity.api.AccountContactApi` (visit's ST04 has its own copy, `visit/service/ReminderChannels`). A new template = seed migration in the same PR, strict `{var}` grammar (ADR-0037); codes in `identity.api.NotificationTemplateCode`. `enqueue` does not check `required_vars` — check them yourself |
| Passwords / OTP | `PasswordEncoder` (BCrypt 10). Inputs over 72 bytes are BR-TK-03, checked before encode **and** before `matches`. `OtpService` (ADR-0010/0011/0023/0025): lock `accounts` first; every tx an `OtpRejectedException` passes through needs `noRollbackFor`; on public endpoints use `prepare` / `issuePrepared` / `findActive` / `settleCheckedOtp` so BCrypt never runs under a row lock |
| Document codes | `platform/sequence/DocumentCodeGenerator` (gap-free, table `document_counters`, ceiling 999 999 per month, ADR-0107); appointments use sequence `appointment_code_seq` (gaps allowed) |
| Swagger | springdoc. Each handler gets `@Operation` copied verbatim from `docs/api/openapi/<m>-v1.yaml`, plus `@ApiErrorDoc` per 4xx and `@Parameter`; every DTO field gets `@Schema(description, example)`. Never write `security` / 401 / 500. `OpenApiContractParityIT` must stay green — it pins the number of documented endpoints (**250**; a new endpoint changes the pin; ADR-0040, convention 10). Two DTOs must not share a simple name (springdoc merges schemas by it): workforce uses `ShiftReasonRequest` because `identity.dto.ReasonRequest` exists |
| JSON | A float into an integer field → 400 `MALFORMED_REQUEST` (ADR-0032) |
| Cache (ADR-0173) | `platform/cache/VersionedCache`: `getOrLoad(region, key, versionKeys, type, loader[, storeIf])` **outside** any tx (facade), `bumpAfterCommit(CacheVersions.X)` on every write path. Entities read by `/api/public/*` and `Account` / `StaffProfile` carry `@EntityListeners(*CacheInvalidation)`; a write that bypasses entities (JPQL / SQL `UPDATE`, `deleteAllInBatch`) on those tables, on `sessions` or on stock must call `bumpAfterCommit` itself (else stale ≤ 3 min, D093). Entries are HMAC-signed (Redis has no password, D056); Redis down ⇒ DB. Off by default and in `test`; cache ITs start their own Redis |
| Rate limit (ADR-0100) | `platform/security/RateLimitFilter` (after `CorsFilter` in `SecurityConfig`, **not** a bean) counts `POST` `login` / `register*` / `password/*` per IP (`getRemoteAddr()`, IPv6 by /64) in `RedisRateLimiter` (Lua fixed window); over the limit → `TooManyRequestsException` → 429 + `Retry-After` before BCrypt, DB and audit. Redis down → fail-open with a circuit-breaker. Config `app.rate-limit.*` / `RATE_LIMIT_*` (not [CFG]); **off in the `test` profile**, only `RateLimitIT` turns it on. A new public path that should be throttled goes into the filter's matchers. **AI group (ADR-0110, BR-AI-09):** the filter already matches `POST /api/public/ai/chat` + `/api/me/ai/chat` with two windows on the same IP — `rl:ai` (10 / 60 s) then `rl:ai-hour` (60 / 3600 s); a request refused by the minute window does not spend hour budget; the endpoints exist (T77b, T77c). `RateLimitProperties` is a record: adding a group changes its constructor |
| Metrics (ADR-0155) | Micrometer → `/actuator/prometheus`, only on the management port 9091 of the `docker` profile (not published; the actuator health moved there too, `/readyz` / `/livez` stay on the app port; `ManagementExposureGuard` refuses to start if `prometheus` is exposed on the app port). Every `@Scheduled` job calls `platform/metrics/JobMetrics.record(job, outcome, items)` in its success and its outer-`catch` branch (setter `@Autowired setJobMetrics`, default `NOOP`; `JobMetricsCoverageTest` fails otherwise). Business counters: `BusinessMetrics.increment` / `add` inside the use-case tx, counted **after commit**; tags only branch id / enums. New names `petcare.<domain>.<event>` |
| Jobs | `module/<m>/job/{Name}Job` with `@Scheduled(cron = "${app.jobs.<name>.cron}", zone = BUSINESS_ZONE_ID)`. Not `@Transactional`; catch and log `<NAME>_FAILED`, never rethrow; MDC `traceId`; cron `"-"` in `application-test.yml`; cron as an env var in `docker-compose.yml` / `.env.example`. Pool = 4 threads, single instance. Existing (cron): `SessionCleanupJob` (03:00), `RefreshTokenCleanupJob` (03:10:11), `OtpTokenCleanupJob` (03:20:17), `FeedbackCleanupJob` ST24 (03:30:31), `NotificationOutboxCleanupJob` (03:40), `NotificationCleanupJob` (03:50:23), `PendingAccountCleanupJob` ST02 (`*/15`), `PriorityNotificationJob` / `NotificationOutboxJob` / `InAppNotificationJob` ST20, `NoShowJob` ST05 (`0 */5`), `AppointmentReminderJob` ST03 (`0 2/5`), `CashierShiftAutoCloseJob` ST13 (`0 4/5`), `PendingOrderDigestJob` ST13 (`0 50 23`), `BoardingNoShowJob` (`0 3/5`), `BoardingOverdueJob` ST15 (`0 1/5`), `StockAlertDigestJob` ST08 (`0 0 7`), `VaccineReminderJob` / `FollowUpReminderJob` ST04 (hourly 07–20h, second 30, minute 10 / 40), `VaccineOverdueJob` ST18 (same hours, minute 25), `KnowledgeIndexJob` ST22 (`45 */5 * * * *`), `ChatLogCleanupJob` ST23 (`29 0 4 * * *`), `OnlineOrderPaymentExpiryJob` ST10 (`20 6/15 * * * *`), `OnlineOrderAutoConfirmJob` ST12 (`40 12 * * * *`), `PaymentTransactionExpiryJob` ST11 (`35 1/5 * * * *`; `PENDING` past `expires_at` + 10 min grace → `EXPIRED`, no gateway call). A job that calls an external provider asks it **outside** any tx, then writes one row per tx (ADR-0161) |

## Transactions, locking, concurrency — digest

Full rules, the **lock-order table per area** and the advisory namespaces (next free **1005**): `docs/architecture/concurrency-locking.md`. **Read it before writing or changing any write flow, job or lock**, plus the ADR of the neighbouring feature.

- One `@Transactional` per use case; never `catch` inside it (rollback-only → `UnexpectedRollbackException`); `noRollbackFor` only for a committed failure counter (OTP, login, current password). BCrypt, an audit after rollback, a cache reload after commit run in a facade **outside** the tx. Calls to an external provider (Gemini) never run inside a tx either.
- Order: authorize → lock → read **under** the lock (never `findById` before locking) → `clock.instant()` → guards → write → `saveAndFlush` → audit + outbox → map.
- `findByIdForUpdate` = `FOR NO KEY UPDATE`; FK checks take only `FOR KEY SHARE`, which does **not** conflict, so a module inserting a row that points at a staff member or pet first locks it `FOR SHARE`. Repository lock methods are `@Transactional(MANDATORY)`. To serialise everything done to one staff member (workforce assign) use `StaffDirectoryApi.findStaffForUpdate` (`FOR NO KEY UPDATE`): two `FOR SHARE` do not exclude each other.
- Lock orders are fixed per area and never reversed (sessions, OTP, staff admin, customer, appointment, visit, sales, cashier, online order, boarding, content, care task, inventory, inpatient, [CFG] edit, branch / catalog edit, ai document, workforce: `docs/architecture/concurrency-locking.md`).
- Isolation: READ COMMITTED; paged reads `readOnly` + REPEATABLE READ; a write that re-reads after a lock wait stays READ COMMITTED.
- Jobs: keyset scan → one record per tx with `FOR NO KEY UPDATE SKIP LOCKED` → re-check → conditional UPDATE (must hit 1 row) → outbox; ≤ 60 s.
- Native SQL: append only the conditions that were sent; keep status literals; bind `LocalTime` as `CAST(:t AS time)`. No `lock_timeout`: a deadlock → 409.

## Persistence

- Schema follows erd §0: PK `BIGINT GENERATED ALWAYS AS IDENTITY` (1–1 tables reuse the FK as PK); FK `<singular>_id`, `ON DELETE RESTRICT`; ROOT / PART / REF tables have `created_at` + `updated_at`, LOG tables only `created_at` and are insert-only; money `BIGINT` VND, business dates `DATE` (Vietnam time), weight `NUMERIC(6,2)`; every enum column `VARCHAR(30)` + `CHECK`. Deliberate deviations: erd §13.
- **Flyway owns the schema** (`BE/src/main/resources/db/migration/`; per-migration table in system-overview §4b). **Never edit an applied migration** — not even a comment: the checksum changes and every DB that ran it fails to start. `ai_chunks.embedding` (`vector(768)`) is deliberately not mapped in the entity (ADR-0130): write with native `CAST(? AS vector)`.
<<<<<<< HEAD
- **Version numbers are shared with BE-2 and not all confirmed with the other dev** (note in 06 §6). Per-migration table: system-overview §4b. **Next free V73** (V72 = guard LLM check, V71 = `ai_reco_copurchase_configs`, V70 = `ai_reco_events`, V69 = `pet_allergies` + item ingredients); V49 only by agreement with BE-2 (a DB that already ran V50 fails validation when V49 arrives, `out-of-order` is off); the ADR-0153 trigger migration (written as V65) is not in the repo yet and takes the next free number when it lands. A DB that ran BE-1's old V55 (workforce) or V56 (feedback) before the 2026-11-23 repair (D069) fails Flyway validation: recreate it. A DB that ran V52 / V53 without V51 needs `SPRING_FLYWAY_OUT_OF_ORDER=true` once; never set it permanently. Before taking any number check `origin/dev` and the other dev's branch.
=======
- **Version numbers are shared with BE-2 and not all confirmed with the other dev** (note in 06 §6). Per-migration table: system-overview §4b. **Next free V73** (V69–V72 taken on `origin/dev`); V49 only by agreement with BE-2 (a DB that already ran V50 fails validation when V49 arrives, `out-of-order` is off); the ADR-0153 trigger migration (written as V65) is not in the repo yet and takes the next free number when it lands. A DB that ran BE-1's old V55 (workforce) or V56 (feedback) before the 2026-11-23 repair (D069) fails Flyway validation: recreate it. A DB that ran V52 / V53 without V51 needs `SPRING_FLYWAY_OUT_OF_ORDER=true` once; never set it permanently. Before taking any number check `origin/dev` and the other dev's branch.
>>>>>>> 12267c4f (test(perf): thêm bộ test tải k6 100/200/500 VU trên stack petcare-perf (ADR-0172))
- **V16 checksum changed:** `571e0fe` removed conflict markers from `V16__appointment_code_sequence.sql` (comments only). A DB that ran the old V16 fails startup with *checksum mismatch for version 16*. No Flyway Maven plugin exists: after checking that `appointment_code_seq` matches, run `UPDATE flyway_schema_history SET checksum = -439054298 WHERE version = '16' AND checksum = -223559679`. Tell BE-2 before they merge.
- The first ADMIN is never seeded: create it with SQL — an `accounts` row (with `phone`) **plus** a `staff_profiles` row (`branch_id` NULL; without it `GET /api/me` is 500); template in system-overview §1. Don't add bootstrap code for it.

## Testing

- **Unit tests** (`*Test`, JUnit 5 + Mockito) for every service or handler that carries a rule or guard: `InOrder` for lock → guard → write order, and error branches write nothing.
- **ITs** (`*IT`, `@SpringBootTest`, `test` profile, `@Import(TestcontainersConfiguration.class)`, real Postgres, never H2) for every FSM and every complex API. FSM tests extend `FsmTransitionTestBase<S>` with an independent copy of the 03 table and **every** valid and invalid pair. One `*FsmIT` per FSM on real beans (no `@MockitoBean`). Each placeholder has a `*Tier3PlaceholderTest` (`PlaceholderAssert`); `Tier3Be2ContractWiringIT` checks the wiring. `ai` ITs use `AiItSupport` + `FakeEmbeddingClient` (never the real Gemini).
- Token in an IT: insert the account with `JdbcTemplate`, then `SessionService.open(...)` inside a `TransactionTemplate`; sessions expire on the same `Clock`, so reopen tokens after moving a `MutableClock` across days (else 401).
<<<<<<< HEAD
- **Isolation between ITs** (era registry, cleanup rules, proven techniques: `docs/architecture/testing-notes.md`): each IT uses its own `MutableClock` era and cleans only that era. A job whose scan has no lower bound (ST02, ST05, ST13, ST15, ST18 overdue, cleanup jobs) touches every older era, so an IT running it takes an era **older than all others** (next **1976**; 1977 = `RecoEventCleanupIT`, 1978 = `PaymentTransactionExpiryIT`); an IT without such a job takes a **future** era (next **2114** (2113 = `RecoEventIT` (S4), 2112 = `GoogleLoginIT`, T94); eras 2042–2051 are used by both dev ITs and workforce ITs, D069). Rows get UUID emails or a per-test tag; `audit_logs` rows are tagged by a random `reason`; an IT that changes `system_configs` restores the V2 value and calls `SystemConfigService.reload()`.
=======
- **Isolation between ITs** (era registry, cleanup rules, proven techniques: `docs/architecture/testing-notes.md`): each IT uses its own `MutableClock` era and cleans only that era. A job whose scan has no lower bound (ST02, ST05, ST13, ST15, ST18 overdue, cleanup jobs) touches every older era, so an IT running it takes an era **older than all others** (next **1977**; 1978 = `PaymentTransactionExpiryIT`); an IT without such a job takes a **future** era (next **2114** (2112 = `GoogleLoginIT`, T94; 2113 = cache ITs, ADR-0173); eras 2042–2051 are used by both dev ITs and workforce ITs, D069). Rows get UUID emails or a per-test tag; `audit_logs` rows are tagged by a random `reason`; an IT that changes `system_configs` restores the V2 value and calls `SystemConfigService.reload()`.
>>>>>>> 12267c4f (test(perf): thêm bộ test tải k6 100/200/500 VU trên stack petcare-perf (ADR-0172))
- **Mockito traps:** re-stub with `doThrow` / `doAnswer`, never `when(mock.call())`; `@MockitoSpyBean` cannot stub a CGLIB-proxied `@Transactional` bean — spy the repository or encoder instead; to call the real bean from a spy stub use `mockingDetails(spy).getMockCreationSettings().getDefaultAnswer()`. A spied repository with `MANDATORY` methods sits behind a Spring proxy: stub on `AopTestUtils.getTargetObject(spy)`, otherwise the stub call hits the tx advice, throws, and leaves a dangling stub for the next call (ADR-0149 N3).
- **Mutation testing is expected for concurrency / transaction guarantees** (remove a lock, add `noRollbackFor`, `REQUIRES_NEW`, `save` instead of `saveAndFlush`, change the isolation) — a test must turn red. Record the mutations in the ADR.

## Frontend (digest — details and traps: `docs/architecture/frontend-notes.md`; read it before writing a screen, hook or mock)

`FE/src/`: `app/` (`App.tsx` router + providers) · `pages/<domain>/<Name>Page.tsx` · `components/{admin,customer,staff,ui}/` · `shared/` (api, stores, components, hooks, types, utils, constants). Server state → React Query; app state → Zustand store per domain. New page ⇒ add the file + register the route in `src/app/App.tsx`. Tests: Vitest, Playwright. Check `docs/INDEX.md` before wiring a page: much of the FE was built against the old spec.

- **HTTP:** one client `shared/api/axios.ts` (`VITE_API_URL`, default `:8081`). Access token 10 min renewed by `refreshSession()` (D055, ADR-0091): user requests and real clicks refresh when < 5 min is left; polls pass `POLL` and never refresh. Errors: `ApiError` (`shared/api/api-error.ts`, 6 envelope fields + `ruleId`). 400 `BR-TK-17` sets `mustChangePassword`.
- **Contract mock** `shared/api/mock/` (on in `npm run dev`; `VITE_API_MOCK=false` in `FE/.env` → real BE). Demo password `Petcare123`, every OTP `123456`. Tier-3 modules (T57) started **mock-only**; `ai` (T82), the shipping fee of `fees` (T80) and `shop` #1–#18 (T67, T68) now go to the real BE in mixed mode (`VITE_API_MOCK_ONLY` in `FE/.env.example` keeps one rule per path the BE still lacks, e.g. shop `cancel-failed`). The modules still on the mock have an error order that is not measured against a real BE and differs between mocks (shop's was measured and fixed on 18/11). A mock must be **no more lenient than the BE** — read the BE controller + DTO before writing one. Mock state in `localStorage` must merge defaults on load.
- **Real-BE traps (T49):** `POST /auth/login` returns **no `branchId`** — use `useStaffBranch()` / `useStaffBranchId()`, never `account.branchId`. "Today" is always `vnDate()` / `todayVn()`. BE lists default to `size=20`. Docker Desktop restarts the user's old `petcare-api` on 8081: run your BE on **8082** and set `VITE_API_URL`.
- **Styling / tests:** un-layered rules (`.table td`, `.input`, …) beat Tailwind v4 utilities — add the `!` suffix. Importing `<App />` in a test starts GSAP intervals that make vitest exit 1 with all tests green (~1 run in 4); `src/test/intervals.ts` (wired in `setup.ts`) clears them — don't reintroduce `ScrollTrigger.killAll()`, and run the full suite several times.
- **Auth / routes:** 7 roles (`shared/types/auth.ts`); `RequireRole`; customer `/pets`, `/booking`, `/review` sit behind `RequireLinkDecision` (BR-TK-19); staff area = `StaffShell` (`/staff/*`, `/admin/*`, menu in `shared/constants/staff-menu.ts`). `App.tsx` route `*` → `NotFoundPage`. Dead code removed at T57 Bước C (7/11); still unused but kept: `AdminPurchasingPage`, `AdminVaccinesPage`, `notifications.store.ts`.

## Gotchas

- **Rebases have committed conflict markers eight times** (7th: BE-1 commit `8f8542d` put markers in `CLAUDE.md` and reached `origin/dev` via PR #30; 8th: the rebase of 2026-11-14 left them in 3 docs and 4 test files, D069). After any rebase / merge run `git grep -nE '^(<{7,}|>{7,})( |$)'` over the whole repo (tests and migrations too: the 9th time left 8-character markers inside `V55` / `V56` SQL) and `mvn clean compile` before pushing; when markers are removed by hand, `git add` every cleaned file. When both sides re-implemented the same thing, keep the owner's version (BE-2 for customer, BE-1 for appointment) — two beans per interface or two methods with one name break the build.
- **ADR and Flyway numbers are global across branches** and have collided before (ADR 0041–0044, 0047–0051, 0088, 0091–0092, 0123–0124; V13). Check `origin/dev` and the other dev's branch first.
- **Large files:** `docs/02-business-rules.md` (~80 KB), `docs/06-module-contracts.md`, `docs/time.md` (~140 KB), `docs/05-erd.md` (1281 lines) — read by section (Grep the heading or rule id), never whole.
- **Port mismatch:** `mvn spring-boot:run` and axios default to 8081; the Vite proxy and Docker use 8080. Set `VITE_API_URL` consistently.
- **Smoke tests on Windows:** `curl.exe` corrupts non-ASCII bytes in arguments (→ 400 `MALFORMED_REQUEST`). Send UTF-8 bodies with `--data-binary @file`.
- **Cross-module `api` interfaces:** a new abstract method breaks every anonymous / stand-in implementation in the other dev's tests (`new VaccinationQueryApi() {…}` in `BoardingBookingIT`). `grep` for `new <Api>() {` and `implements <Api>` before adding one, and tell the other dev. That is why tier-3 additions are `default` placeholders.
- **Postgres must have pgvector (V34+, ADR-0110):** compose, CI and Testcontainers use `pgvector/pgvector:pg17`. Windows Postgres and `postgres:17` containers fail Flyway on V34 (`CREATE EXTENSION vector` needs a superuser). The image is Debian 12 (glibc 2.36), `postgres:17` is Debian 13 (2.41): an old volume opens but prints `collation version mismatch` and string indexes may be wrong — `pg_dump -Fc` + `pg_restore` into a new container, or in each DB (also `template1`) `REINDEX DATABASE <db>; ALTER DATABASE <db> REFRESH COLLATION VERSION;` (ADR-0110 §2). Compose still names the volume `postgres_data`, so run that fix once after pulling.
- **CI (`.github/workflows/ci.yml`, ADR-0121):** triggers on `main, dev`. A PR runs the conflict-marker `git grep`, `mvn clean compile`, `mvn test` (unit; Docker for `PetcareApplicationTests`) and the FE job (`tsc`, lint with `|| true`, build). `integration-tests` (`mvn verify`, all ITs) runs only on push to `main` or `workflow_dispatch`, so IT-only breakage shows late: still run the ITs in groups locally before merging. Never run on a real Actions runner yet. The 3 `FE/src/test/seed-dev*` files are excluded from `tsc` because they import the gitignored `FE/scripts/`.
- **FE test coupled to BE migrations (D065):** `FE/src/shared/api/mock/identity-admin.mock.test.ts` reads `BE/.../db/migration` and compares every [CFG] key / template row; its SQL reader applies `DELETE FROM system_configs WHERE key = …` and `DELETE FROM notification_templates WHERE code IN (…)` (V27, V51) and refuses every other DELETE / TRUNCATE / UPDATE form, so the next migration that edits those two tables in another way turns it red until the reader learns that form; it is not part of CI.
- **`SalesOrder` `@Version` is only a tripwire** (D045 paid, ADR-0132, V54): still lock via a locking `VisitOrderApi` method first and read after — an entity loaded before the lock now fails with 409 instead of silently overwriting `total_amount` (a line-column-only change such as `transferOwnerTo` is not covered).
- **`page × size` over `int` → 500:** Spring Data JPA throws `InvalidDataAccessApiUsageException` when the offset exceeds `Integer.MAX_VALUE`, and nothing maps it. A new list endpoint clamps `page` like workforce `ShiftAssignmentService.pageOf` (`size` 1–100, `page` ≤ `Integer.MAX_VALUE / size`); other modules still have the old pattern (D075).
- **OSIV is off** (ADR-0020): map to DTOs inside the service tx; a lazy access in a controller throws.
- **`@NotBlank` lets Unicode-only whitespace through** (Hibernate Validator uses `trim()`, so `U+3000` passes) while `String.strip()` removes it: a service or entity that strips and then rejects an empty string answers 500 instead of 400. Use a `strip()`-based constraint (`workforce.dto.StrippedNotBlank`); still open for `CreateShiftRequestRequest` and `CreateShiftDefinitionRequest.name` (D072-h).
- **`BigDecimal.setScale` before the bound check is a denial of service (D081):** a 12-byte JSON number such as `1e-100000000` makes `setScale(2)` run for seconds or forever (`1e-999999999` throws `ArithmeticException` → 500). Compare with `compareTo` first, then round (`AdmissionObservation.invalidReason`); `PetWeightApiService.normalize` still has the old order.
- **BCrypt `matches` only compares the first 72 bytes:** reject longer input before matching.
- **`docs/dept/` is gitignored:** BE-2 never sees the debt files. Anything BE-2 needs goes into `docs/06-module-contracts.md` §6. Don't un-ignore it without asking.
- **Skills** live in `.opencode/skills/` (`designing-apis`, `postman-api-testing`); there is no `.claude/skills/`.
- `hs_err_pid*.log` / `replay_pid*.log` are JVM crash dumps; `.ua/` is tooling scratch.

## After finishing a change

1. Contract change: edit `docs/api/generator/m_<module>.py`, regenerate, run the check. Cross-module interface change: `docs/06-module-contracts.md`.
2. New technical decision: `docs/adr/00nn-*.md` + `docs/adr/INDEX.md` (+ the grouped line in `docs/INDEX.md` §5).
3. Debt left or paid: `docs/dept/D<nnn>-*.md` + `docs/dept/INDEX.md`.
4. State: `docs/architecture/system-overview.md` (one short §3.2 row per feature + one header-log line, keep 5; detail goes to the ADR), `docs/time.md` (task status).
5. **This file:** only when something system-wide changes — the state table, a lock order, a platform tool, a new gotcha, the next free V / ADR / era number. Keep feature history, per-task logs and test-run history out of it; FE detail goes to `frontend-notes.md`.
6. Never `git add` / `commit` / `push` unless the user asks.
