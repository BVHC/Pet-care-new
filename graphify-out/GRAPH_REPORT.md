# Graph Report - Pet-care-new  (2026-10-08)

## Corpus Check
- cluster-only mode — file stats not available

## Summary
- 2939 nodes · 7813 edges · 135 communities (96 shown, 39 thin omitted)
- Extraction: 97% EXTRACTED · 3% INFERRED · 0% AMBIGUOUS · INFERRED: 261 edges (avg confidence: 0.85)
- Token cost: 83,693 input · 3,101 output

## Graph Freshness
- Built from commit: `49e01076`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- Staff Workspace Pages
- UI Component Library
- Customer Profile Management
- Base UI Components
- Test Infrastructure
- System Config Keys
- Shop Mock Data
- Security Utilities
- Auth Integration Tests
- Admin Layout Navigation
- FSM State Transitions
- Query API Contracts
- Config Tests
- Audit Logging System
- Session Cleanup Job
- API Spec Generator
- Medical SOAP Panels
- Core Service Classes
- Account Management
- Staff Workspace Panels
- Session JWT Security
- Check-in Workflow
- Workspace Tests
- Workspace Layout
- Package Metadata
- Date Picker
- Catalog Dashboard
- Visit Line Operations
- Shared TypeScript Types
- Account Session Entities
- Test Probe Controllers
- Button Badge Components
- Auth Pages Shell
- Catalog Query API
- Branch Scope Security
- Frontend Dependencies
- Grooming Workspace
- Toast Notifications
- Browser Mock Database
- Security Config JWT
- Query Client Hooks
- Security Principal Types
- UI Primitive Components
- Config Service Tests
- View Builder
- DB Schema Migration IT
- Session Auth Tests
- Dev Dependencies
- Card Select UI
- Audit Entry Recorder
- TypeScript Config
- Event Transaction IT
- AI Chat Companion
- Clinic API Client
- Clinic Business Rules
- Account Role Events
- System Config Service
- Error Code Enum
- Exception Mapping
- JWT Token Tests
- Animated Hero Pet
- Staff Workspaces
- Pets Management Page
- Auth API Client
- Session Validator
- Landing Page CTA
- Product API Client
- Button Card Components
- Boarding Query API
- Access Denied Handler
- Notification Bell UI
- Concurrency Exceptions
- Order State Store
- Password Change Guard
- Security Filters
- Home Page Mock Data
- Spring Security Config
- Branch Query API
- Contract Validation
- Customer Home Mock
- Site Header Nav
- Visit Order API
- Visit Query API
- E2E Test Specs
- Sales Report API
- OpenAPI Config
- Shopping Cart
- Reviews Page
- Care Task API
- Config Key Types
- Password Interceptor Tests
- JWT Auth Filter
- NPM Scripts
- Real-time Updates
- Pet Health Tracking
- Stock Inventory API
- App Entry Modal
- Admin Users Page
- Admin AI & Documents
- TypeScript Configuration
- Appointment API
- Notification System
- Customer Account Linking
- Access Control Exceptions
- Customer News Feed
- Formatting Utilities
- Appointment Queries
- Customer Contact Lookup
- Order Queries
- Spring Boot Application
- Admin Purchasing
- Branch Events
- Stock Availability
- Stock Reporting
- Boarding Order API
- Clock Utilities
- Process Steps UI
- Checkout Flow
- API Response Wrapper
- Pagination Response
- Application Constants
- News Data
- Vite Build Config
- Feedback Queries
- Notification Templates
- Shift Management
- Prescription API
- TypeScript Types
- Pet Ownership Transfer
- Maven Module Definition

## God Nodes (most connected - your core abstractions)
1. `react` - 124 edges
2. `cn()` - 112 edges
3. `lucide-react` - 100 edges
4. `ConfigKey` - 74 edges
5. `AuthenticationIT` - 69 edges
6. `App()` - 67 edges
7. `Badge()` - 52 edges
8. `Button` - 52 edges
9. `DetailModal()` - 51 edges
10. `react-router-dom` - 49 edges

## Surprising Connections (you probably didn't know these)
- `renderDesk()` --calls--> `ReceptionWorkspacePage()`  [EXTRACTED]
  FE/src/pages/staff/ReceptionWorkspacePage.test.tsx → FE/src/pages/staff/ReceptionWorkspacePage.tsx
- `DialogFooter()` --calls--> `cn()`  [EXTRACTED]
  FE/src/components/ui/dialog.tsx → FE/src/lib/utils.ts
- `DialogHeader()` --calls--> `cn()`  [EXTRACTED]
  FE/src/components/ui/dialog.tsx → FE/src/lib/utils.ts
- `renderBoard()` --calls--> `GroomingBoard()`  [EXTRACTED]
  FE/src/components/staff/grooming/GroomingBoard.test.tsx → FE/src/components/staff/grooming/GroomingBoard.tsx
- `renderExamRoom()` --calls--> `DoctorWorkspacePage()`  [EXTRACTED]
  FE/src/pages/staff/DoctorWorkspacePage.test.tsx → FE/src/pages/staff/DoctorWorkspacePage.tsx

## Import Cycles
- None detected.

## Communities (135 total, 39 thin omitted)

### Community 0 - "Staff Workspace Pages"
Cohesion: 0.03
Nodes (89): DoctorWorkspacePage, GroomingWorkspacePage, queryClient, ReceptionWorkspacePage, AccountSidebar(), AccountSidebarProps, NavItem(), RotatingBadgeProps (+81 more)

### Community 1 - "UI Component Library"
Cohesion: 0.04
Nodes (67): Badge(), BadgeProps, ButtonProps, InputProps, ConfirmModalProps, DetailModalProps, FormModalProps, ModalDescription() (+59 more)

### Community 2 - "Customer Profile Management"
Cohesion: 0.06
Nodes (57): AddressBook(), handleDelete(), handleSetDefault(), handleSubmit(), loadAddresses(), AddressBookProps, ProfileLinking(), handleDecline() (+49 more)

### Community 3 - "Base UI Components"
Cohesion: 0.12
Nodes (63): App(), Button, Card, CardContent, Input, ConfirmModal(), DetailModal(), FormModal() (+55 more)

### Community 4 - "Test Infrastructure"
Cohesion: 0.07
Nodes (6): SystemConfigApi, TestBeans, SessionCleanupScheduleIT, SystemConfigIT, PetcareApplicationTests, TestcontainersConfiguration

### Community 5 - "System Config Keys"
Cohesion: 0.04
Nodes (53): ConfigKey, ACCOUNT_PENDING_TTL_HOURS, ADDRESS_MAX_PER_CUSTOMER, APPOINTMENT_LATE_CANCEL_HOURS, APPOINTMENT_MAX_ADVANCE_DAYS, APPOINTMENT_MAX_BOOKED_PER_PET, APPOINTMENT_MAX_RESCHEDULES, APPOINTMENT_MIN_LEAD_HOURS (+45 more)

### Community 6 - "Shop Mock Data"
Cohesion: 0.06
Nodes (47): BRAND_BY_ID, BRANDS, CATEGORIES, CATEGORY_LABELS, CategoryId, PET_TYPES, PRICE_BANDS, PRODUCTS (+39 more)

### Community 9 - "Admin Layout Navigation"
Cohesion: 0.09
Nodes (36): AdminHeader(), AdminHeaderProps, ADMIN_MENU, AdminSidebar(), AdminSidebarProps, ALL_ROLES, MenuItem, MenuSection (+28 more)

### Community 10 - "FSM State Transitions"
Cohesion: 0.07
Nodes (10): InvalidStateTransitionException, StateMachineBase, Transitionable, FsmTransitionTestBase, SampleStatus, ACTIVE, CLOSED, DRAFT (+2 more)

### Community 11 - "Query API Contracts"
Cohesion: 0.07
Nodes (14): AppointmentReportApi, NoShowRow, ServiceGroup, BOARDING, GROOMING, MEDICAL, FeedbackReportApi, FeedbackStatRow (+6 more)

### Community 12 - "Config Tests"
Cohesion: 0.09
Nodes (4): ConfigKeyTest, SessionCleanupPropertiesTest, TraceIdFilterTest, GlobalExceptionHandlerTest

### Community 13 - "Audit Logging System"
Cohesion: 0.11
Nodes (5): AuditRecorderIT, LockSnapshot, AuditRecorderTest, Snapshot, TestPrincipal

### Community 14 - "Session Cleanup Job"
Cohesion: 0.09
Nodes (4): SessionCleanupJob, SessionCleanupProperties, SessionCleanupJobTest, SessionCleanupIT

### Community 15 - "API Spec Generator"
Cohesion: 0.08
Nodes (8): emit(), _flow_ok(), _key(), Module, Op, prop(), _scalar(), _type()

### Community 16 - "Medical SOAP Panels"
Cohesion: 0.10
Nodes (32): Props, LinePicker(), LockNotice(), Props, SoapEditor(), SoapField(), Vital(), CheckoutPanel() (+24 more)

### Community 18 - "Account Management"
Cohesion: 0.11
Nodes (10): BookingRestrictionApi, AccountStatus, ACTIVE, DISABLED, PENDING, AccountRepository, SessionAuthView, SessionRepository (+2 more)

### Community 19 - "Staff Workspace Panels"
Cohesion: 0.20
Nodes (31): DoctorQueue(), PatientPanel(), SoapPanel(), GroomCard(), CatalogPanel, ArrivalsList(), DeskTab, FrontDeskPanel() (+23 more)

### Community 20 - "Session JWT Security"
Cohesion: 0.09
Nodes (4): JtiHasher, OpenedSession, SessionService, SessionServiceTest

### Community 21 - "Check-in Workflow"
Cohesion: 0.11
Nodes (25): resolveAssignee(), UNASSIGNED, CheckInDialog(), CheckInForm(), ReceiptDialog(), GROUPS, ShortcutHelp(), Dialog() (+17 more)

### Community 22 - "Workspace Tests"
Cohesion: 0.10
Nodes (24): renderBoard(), renderExamRoom(), VET, DESK, renderDesk(), clinicApi, NOW, record (+16 more)

### Community 23 - "Workspace Layout"
Cohesion: 0.11
Nodes (23): LiveRegion(), Props, State, WorkspaceErrorBoundary, ICONS, Sidebar(), WorkspaceLayout(), WorkspaceShell() (+15 more)

### Community 24 - "Package Metadata"
Cohesion: 0.06
Nodes (32): description, name, type, version, autoprefixer, clsx, date-fns, eslint (+24 more)

### Community 25 - "Date Picker"
Cohesion: 0.09
Nodes (24): DatePicker(), DatePickerProps, DISPLAY_FMT, DOW_SHORT, formatDisplay(), MONTH_NAMES, pad2(), parseIso() (+16 more)

### Community 26 - "Catalog Dashboard"
Cohesion: 0.09
Nodes (26): FILTERS, Size, SIZES, STATUS_TONE, Variant, VARIANTS, WsButtonProps, ACTIVITY_DOT (+18 more)

### Community 27 - "Visit Line Operations"
Cohesion: 0.22
Nodes (33): addVisitLine(), assertLineEditor(), assertPosition(), assertRecordWriter(), assignVisit(), availableStock(), callVisit(), cancelVisit() (+25 more)

### Community 28 - "Shared TypeScript Types"
Cohesion: 0.07
Nodes (32): ApiResponse, Appointment, AppointmentFilters, AppointmentStatus, AuthTokens, Cart, Diagnosis, Invoice (+24 more)

### Community 29 - "Account Session Entities"
Cohesion: 0.21
Nodes (7): Account, Session, StaffProfile, SystemConfig, AuditLogEntity, CreatedAtEntity, TimestampedEntity

### Community 30 - "Test Probe Controllers"
Cohesion: 0.11
Nodes (4): ProbeController, PetRequest, ThrowingController, PingController

### Community 31 - "Button Badge Components"
Cohesion: 0.08
Nodes (24): Badge(), BadgeProps, BadgeSize, BadgeVariant, sizeStyles, variantStyles, Button(), ButtonProps (+16 more)

### Community 32 - "Auth Pages Shell"
Cohesion: 0.19
Nodes (24): AuthField(), GoogleButton(), OrDivider(), Props, SubmitButton(), AuthShell(), Props, ForgotPasswordPage() (+16 more)

### Community 33 - "Catalog Query API"
Cohesion: 0.09
Nodes (18): CatalogQueryApi, KennelTypeInfo, ProductInfo, ProtocolDose, ServiceInfo, MedicalType, EXAM, VACCINE (+10 more)

### Community 34 - "Branch Scope Security"
Cohesion: 0.20
Nodes (3): BranchScope, BranchScopeTest, Principal

### Community 35 - "Frontend Dependencies"
Cohesion: 0.07
Nodes (30): dependencies, axios, class-variance-authority, clsx, date-fns, gsap, @gsap/react, @hookform/resolvers (+22 more)

### Community 36 - "Grooming Workspace"
Cohesion: 0.15
Nodes (22): Props, COLUMN_TITLE, GroomingBoard(), columnAt(), DragGhost, useBoardDrag(), WorkspaceHeader(), GroomingWorkspacePage() (+14 more)

### Community 37 - "Toast Notifications"
Cohesion: 0.12
Nodes (26): Toast, ToastAction, ToastActionElement, ToastClose, ToastDescription, ToastProps, ToastTitle, toastVariants (+18 more)

### Community 38 - "Browser Mock Database"
Cohesion: 0.12
Nodes (28): CLINIC_DB_KEY, ClinicDb, CUSTOMERS, PETS, PRODUCTS, SERVICES, STAFF, ActivityEntry (+20 more)

### Community 39 - "Security Config JWT"
Cohesion: 0.10
Nodes (4): CorsConfig, CorsProperties, JwtProperties, JwtTokenService

### Community 40 - "Query Client Hooks"
Cohesion: 0.15
Nodes (23): INVALIDATE, QUERY_KEYS, MoveTarget, notifyError(), useAssignVisit(), useCancelVisit(), useCheckIn(), useCollectPayment() (+15 more)

### Community 41 - "Security Principal Types"
Cohesion: 0.11
Nodes (9): AccountPrincipal, AuditPrincipal, AccessScope, BRANCH, CHAIN, OWNER, SecurityPrincipal, AccountPrincipalTest (+1 more)

### Community 42 - "UI Primitive Components"
Cohesion: 0.12
Nodes (19): CardDescription, CardFooter, Label(), ScrollArea(), ScrollBar(), SheetContent(), SheetDescription(), SheetFooter() (+11 more)

### Community 43 - "Config Service Tests"
Cohesion: 0.22
Nodes (3): ConfigRow, SystemConfigRepositoryStub, SystemConfigServiceTest

### Community 44 - "View Builder"
Cohesion: 0.10
Nodes (3): ViewBuilder, Principal, SecurityConfigTest

### Community 48 - "Dev Dependencies"
Cohesion: 0.08
Nodes (24): devDependencies, autoprefixer, eslint, eslint-plugin-react-hooks, eslint-plugin-react-refresh, jsdom, @playwright/test, postcss (+16 more)

### Community 49 - "Card Select UI"
Cohesion: 0.18
Nodes (19): CardHeader, CardTitle, Select(), SelectContent(), SelectItem(), SelectLabel(), SelectScrollDownButton(), SelectScrollUpButton() (+11 more)

### Community 50 - "Audit Entry Recorder"
Cohesion: 0.14
Nodes (3): AuditEntry, AuditLogRepository, AuditRecorder

### Community 52 - "TypeScript Config"
Cohesion: 0.09
Nodes (21): compilerOptions, allowImportingTsExtensions, baseUrl, isolatedModules, jsx, lib, module, moduleResolution (+13 more)

### Community 53 - "Event Transaction IT"
Cohesion: 0.19
Nodes (6): DomainEventTransactionIT, ProbeEvent, ProbeHandlerService, ProbeListener, ProbePublisherService, TestBeans

### Community 54 - "AI Chat Companion"
Cohesion: 0.16
Nodes (16): ChatMessage, DIALOGUES, getAIResponse(), InteractiveMascotCompanion(), QUICK_PROMPTS, PublicLayout(), FooterCol(), SiteFooter() (+8 more)

### Community 55 - "Clinic API Client"
Cohesion: 0.19
Nodes (20): AddLineInput, CheckInInput, customerOf(), getCatalog(), getDashboardSummary(), getOpenShift(), isToday(), listArrivals() (+12 more)

### Community 56 - "Clinic Business Rules"
Cohesion: 0.16
Nodes (18): OrderStatus, ShiftStatus, VisitStatus, BAND, callViolation(), canTransitionVisit(), CLINIC_CFG, completeViolation() (+10 more)

### Community 57 - "Account Role Events"
Cohesion: 0.13
Nodes (12): AccountLockedEvent, Role, ADMIN, BRANCH_MANAGER, CARETAKER, CUSTOMER, RECEPTIONIST, SUPER_MANAGER (+4 more)

### Community 59 - "Error Code Enum"
Cohesion: 0.12
Nodes (13): ErrorCode, ACCESS_DENIED, ACCESS_DENIED_SCOPE_MISMATCH, BUSINESS_RULE_VIOLATION, CONCURRENCY_CONFLICT, INTERNAL_ERROR, INVALID_STATE_TRANSITION, MALFORMED_REQUEST (+5 more)

### Community 62 - "Animated Hero Pet"
Cohesion: 0.13
Nodes (17): cellStyle(), CLOCKWISE, Direction, DIRECTIONS, GazeTrackingHeroPet(), GazeTrackingHeroPetProps, layerStyle, PAYOFFS (+9 more)

### Community 63 - "Staff Workspaces"
Cohesion: 0.18
Nodes (13): CheckInTarget, DoctorWorkspacePage(), Pane, PANES, View, VIEWS, useVisitDetail(), comboOf() (+5 more)

### Community 64 - "Pets Management Page"
Cohesion: 0.13
Nodes (18): EMPTY_FORM, EmptyState(), fmtVnd(), MedicalRecord, MOCK_PETS, Pet, PET_MEDICAL, PET_ORDERS (+10 more)

### Community 65 - "Auth API Client"
Cohesion: 0.18
Nodes (13): authApi, decodeUser(), LoginPayload, RegisterPayload, RegisterResult, TokenPair, tokenStore, apiClient (+5 more)

### Community 66 - "Session Validator"
Cohesion: 0.22
Nodes (3): SessionAuthenticator, TokenClaims, JwtAuthenticationFilterTest

### Community 67 - "Landing Page CTA"
Cohesion: 0.17
Nodes (12): BRANCHES, ContactVetCTA(), NoCagesPhilosophy(), OurServicesStage(), ServiceItem, SERVICES, ReviewItem, REVIEWS (+4 more)

### Community 68 - "Product API Client"
Cohesion: 0.16
Nodes (16): BackendProduct, CATEGORY_NAME_TO_SLUG, mapToProduct(), PaginatedResponse, useProduct(), useProducts(), Brand, BRANDS (+8 more)

### Community 69 - "Button Card Components"
Cohesion: 0.18
Nodes (13): Button, ButtonProps, Card(), CardContent(), CardFooter(), CardHeader(), CardProps, CardTitle() (+5 more)

### Community 70 - "Boarding Query API"
Cohesion: 0.15
Nodes (10): BoardingQueryApi, BookedStay, StayStatus, BOOKED, CANCELLED, CHECKED_IN, CHECKED_OUT, NO_SHOW (+2 more)

### Community 72 - "Notification Bell UI"
Cohesion: 0.16
Nodes (13): CATEGORY_META, formatRelative(), NotificationBell(), NotificationCategory, NotificationItem, NotificationsState, SEED, useNotificationsStore (+5 more)

### Community 73 - "Concurrency Exceptions"
Cohesion: 0.14
Nodes (3): ConcurrencyConflictException, PlatformException, ResourceNotFoundException

### Community 74 - "Order State Store"
Cohesion: 0.16
Nodes (9): Order, OrderLine, OrderState, OrderStatus, PaymentMethod, PaymentStatus, ShipTo, useOrderStore (+1 more)

### Community 75 - "Password Change Guard"
Cohesion: 0.18
Nodes (3): IdentityWebConfig, MustChangePasswordInterceptor, BusinessRuleViolationException

### Community 77 - "Home Page Mock Data"
Cohesion: 0.13
Nodes (13): CATEGORIES, Category, DOCTORS, FAQS, FEATURED, FeaturedProduct, HERO_POPS, PARTNERS (+5 more)

### Community 79 - "Branch Query API"
Cohesion: 0.19
Nodes (6): BranchQueryApi, BranchStatus, ACTIVE, DRAFT, BranchSummary, TimeRange

### Community 80 - "Contract Validation"
Cohesion: 0.14
Nodes (7): dir, ENVELOPE, files, globalOps, METHODS, root, walk()

### Community 81 - "Customer Home Mock"
Cohesion: 0.14
Nodes (13): CATEGORIES, Category, DOCTORS, FAQS, FEATURED, FeaturedProduct, HERO_POPS, PARTNERS (+5 more)

### Community 82 - "Site Header Nav"
Cohesion: 0.18
Nodes (12): buildShopMegaMenu(), isHeaderCollapsed(), MegaMenuColumn, MegaMenuItem, DropdownItem, MAIN_NAV, SHOP_CATEGORIES, SHOP_MEGA_MENU (+4 more)

### Community 84 - "Visit Query API"
Cohesion: 0.18
Nodes (7): VisitQueryApi, VisitStatus, CANCELLED, COMPLETED, IN_PROGRESS, WAITING, VisitSummary

### Community 85 - "E2E Test Specs"
Cohesion: 0.29
Nodes (9): sizes, DemoUser, DESK, GROOMER, MANAGER, Role, signIn(), VET_AT_DESK (+1 more)

### Community 86 - "Sales Report API"
Cohesion: 0.23
Nodes (8): OrderSource, BOARDING, RETAIL, VISIT, LostRevenueRow, RevenueRow, SalesReportApi, ServiceCountRow

### Community 87 - "OpenAPI Config"
Cohesion: 0.23
Nodes (3): OpenApiConfig, SchedulingConfig, Config

### Community 88 - "Shopping Cart"
Cohesion: 0.29
Nodes (8): CartItemRow(), CartPage(), EmptyState(), OrderSummary(), vnd, CartState, useCartStore, CartItem

### Community 89 - "Reviews Page"
Cohesion: 0.22
Nodes (10): GOOGLE_REVIEWS, GOOGLE_STATS, GoogleReview, RatingBar(), ReviewsPage(), SERVICE_REVIEWS, ServiceReview, SERVICES (+2 more)

### Community 90 - "Care Task API"
Cohesion: 0.24
Nodes (7): CareTaskApi, CareTaskType, FOLLOW_UP_DUE, PICKUP_OVERDUE, VACCINE_DUE, VACCINE_OVERDUE, NewCareTask

### Community 91 - "Config Key Types"
Cohesion: 0.22
Nodes (5): ConfigValueType, BOOL, DECIMAL, INT, TIME

### Community 94 - "NPM Scripts"
Cohesion: 0.22
Nodes (9): scripts, build, dev, format, lint, preview, test, test:e2e (+1 more)

### Community 95 - "Real-time Updates"
Cohesion: 0.33
Nodes (6): ApiError, denied(), LIVE_REFRESH_MS, liveQuery, retryDelay(), shouldRetry()

### Community 96 - "Pet Health Tracking"
Cohesion: 0.25
Nodes (5): PetApi, WeightSource, INTAKE, OWNER, VET

### Community 97 - "Stock Inventory API"
Cohesion: 0.32
Nodes (3): SaleLine, Shortage, StockApi

### Community 98 - "App Entry Modal"
Cohesion: 0.29
Nodes (4): GlobalModal(), queryClient, Modal(), react-dom

### Community 99 - "Admin Users Page"
Cohesion: 0.32
Nodes (7): StatusBadge(), MOCK_USERS, RoleBadge(), ROLES, User, UserFormData, UserRole

### Community 100 - "Admin AI & Documents"
Cohesion: 0.25
Nodes (7): CATEGORY_MAP, ChatLog, DocCategory, DocStatus, MOCK_CHAT_LOGS, MOCK_DOCS, RAGDocument

### Community 101 - "TypeScript Configuration"
Cohesion: 0.25
Nodes (7): compilerOptions, allowSyntheticDefaultImports, composite, module, moduleResolution, skipLibCheck, include

### Community 103 - "Notification System"
Cohesion: 0.38
Nodes (5): Channel, EMAIL, IN_APP, NotificationApi, NotificationRequest

### Community 106 - "Customer News Feed"
Cohesion: 0.29
Nodes (4): IMG, NEWS_ARTICLES, NEWS_CATEGORIES, NewsArticle

### Community 107 - "Formatting Utilities"
Cohesion: 0.52
Nodes (5): cn(), formatDate(), formatDateTime(), formatVnd(), truncate()

### Community 109 - "Customer Contact Lookup"
Cohesion: 0.47
Nodes (3): CustomerContact, CustomerQueryApi, LinkCandidate

### Community 112 - "Admin Purchasing"
Cohesion: 0.33
Nodes (5): formatCurrency(), MOCK_PURCHASES, PurchaseOrder, PurchaseStatus, StatusBadgeLocal()

### Community 113 - "Branch Events"
Cohesion: 0.40
Nodes (4): BranchClinicCancellationEvent, Cause, HOLIDAY_ADDED, OPENING_HOURS_REDUCED

### Community 115 - "Stock Reporting"
Cohesion: 0.60
Nodes (3): ExpiringLotRow, LowStockRow, StockReportApi

### Community 118 - "Process Steps UI"
Cohesion: 0.40
Nodes (4): FAN, StackingProcessCards(), StepItem, STEPS

### Community 119 - "Checkout Flow"
Cohesion: 0.50
Nodes (4): CheckoutPage(), formatVnd(), MOCK_CART, PAYMENT_METHODS

### Community 122 - "Application Constants"
Cohesion: 0.50
Nodes (3): API_ENDPOINTS, ROLES, STORAGE_KEYS

## Knowledge Gaps
- **645 isolated node(s):** `AccountSidebarProps`, `RotatingBadgeProps`, `Appointment`, `ApptService`, `ApptStatus` (+640 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 952 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **39 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `react` connect `UI Component Library` to `Staff Workspace Pages`, `Customer Profile Management`, `Base UI Components`, `Shop Mock Data`, `Admin Layout Navigation`, `Medical SOAP Panels`, `Staff Workspace Panels`, `Check-in Workflow`, `Workspace Layout`, `Package Metadata`, `Date Picker`, `Catalog Dashboard`, `Button Badge Components`, `Auth Pages Shell`, `Grooming Workspace`, `Toast Notifications`, `UI Primitive Components`, `Card Select UI`, `AI Chat Companion`, `Animated Hero Pet`, `Staff Workspaces`, `Pets Management Page`, `Landing Page CTA`, `Button Card Components`, `Notification Bell UI`, `Site Header Nav`, `Reviews Page`, `App Entry Modal`, `Admin Users Page`, `Admin AI & Documents`, `Admin Purchasing`, `Process Steps UI`, `Checkout Flow`?**
  _High betweenness centrality (0.084) - this node is a cross-community bridge._
- **What connects `AccountSidebarProps`, `RotatingBadgeProps`, `Appointment` to the rest of the system?**
  _645 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `Staff Workspace Pages` be split into smaller, more focused modules?**
  _Cohesion score 0.03123249299719888 - nodes in this community are weakly interconnected._
- **Why does `lucide-react` connect `Staff Workspace Pages` to `UI Component Library`, `Customer Profile Management`, `Base UI Components`, `Shop Mock Data`, `Admin Layout Navigation`, `Medical SOAP Panels`, `Staff Workspace Panels`, `Check-in Workflow`, `Workspace Layout`, `Package Metadata`, `Date Picker`, `Catalog Dashboard`, `Button Badge Components`, `Auth Pages Shell`, `Grooming Workspace`, `Toast Notifications`, `UI Primitive Components`, `Card Select UI`, `AI Chat Companion`, `Animated Hero Pet`, `Staff Workspaces`, `Pets Management Page`, `Landing Page CTA`, `Notification Bell UI`, `Home Page Mock Data`, `Customer Home Mock`, `Site Header Nav`, `Shopping Cart`, `Reviews Page`, `Admin Users Page`, `Admin AI & Documents`, `Admin Purchasing`, `Checkout Flow`?**
  _High betweenness centrality (0.052) - this node is a cross-community bridge._
- **Should `UI Component Library` be split into smaller, more focused modules?**
  _Cohesion score 0.04196738839882384 - nodes in this community are weakly interconnected._
- **Why does `cn()` connect `UI Primitive Components` to `UI Component Library`, `Base UI Components`, `Grooming Workspace`, `Admin Users Page`, `Toast Notifications`, `Admin Layout Navigation`, `Medical SOAP Panels`, `Card Select UI`, `Staff Workspace Panels`, `Check-in Workflow`, `Workspace Layout`, `Catalog Dashboard`, `Staff Workspaces`?**
  _High betweenness centrality (0.013) - this node is a cross-community bridge._
- **Should `Customer Profile Management` be split into smaller, more focused modules?**
  _Cohesion score 0.061815336463223784 - nodes in this community are weakly interconnected._