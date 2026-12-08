# ADR-0168: AI v2 S2 — Nhắc chăm sóc đúng thời điểm và `VisitQueryApi.findPendingFollowUpDate` (`T98`)

**Ngày:** 2026-12-04  
**Trạng thái:** Proposed (đã cài trên `dev`; phần `visit` I-14 cài thay BE-1 theo duyệt của Hiến 3/12/2026, chờ BE-1 xác nhận)  
**Task:** T98 (lát S2 của lộ trình AI gợi ý cá nhân hóa v2)  
**Liên quan:** ADR-0082 / ADR-0084 (`ST04`, hủy nhắc tái khám), ADR-0133, ADR-0165..0167, `docs/06-module-contracts.md` §6b `#28`, `docs/07-ai-subsystem.md` (`I-14`, `BR-AI-18`, `BR-AI-39`)

## Quyết định

1. **Tách `reminders[]` khỏi danh sách chấm điểm và khỏi `RecommendationCache`:**
   - `RecommendationResponse` thêm `reminders: List<CareReminder>` (`type ∈ VACCINE_OVERDUE, FOLLOW_UP_DUE, VACCINE_DUE_SOON, BIRTHDAY_SOON`; `urgency ∈ HIGH, MEDIUM, LOW`).
   - `CareReminderService` tính ngoài `RecommendationCache` vì dữ liệu phụ thuộc ngày hiện tại (`LocalDate.now(clock)`) và thay đổi ngay khi khách đặt lịch Khám / đi khám mới. Khi gọi `#4` với `group` khác `null`, `reminders` trả rỗng `[]` (thẻ nhắc là tổng thể theo thú ở đầu trang).
2. **Làm rõ ranh giới `BR-AI-18`:**
   - `BR-AI-18` vẫn cấm gợi ý dịch vụ `MEDICAL` hay thuốc/vaccine trong `items[]` (có điểm). Thẻ nhắc chăm sóc (`reminders[]`) chỉ phản ánh lịch tiêm chủng quá hạn / sắp đến, tái khám đã ghi trong bệnh án, hoặc sinh nhật trong 14 ngày tới rồi dẫn tới `/booking`; không bao giờ nêu tên thuốc, liều hay chẩn đoán.
3. **Method đọc chéo mới `I-14`: `VisitQueryApi.findPendingFollowUpDate(long petId, LocalDate today)` (module `visit`):**
   - Tìm bệnh án thuộc `petId` có `visits.status = 'COMPLETED'`, `locked_at IS NOT NULL`, `follow_up_cancelled_at IS NULL`, `follow_up_date BETWEEN today AND today + reminder.follow_up_days_before`.
   - **Không** lọc `follow_up_reminded_at IS NULL` để thẻ nhắc trong ứng dụng vẫn hiển thị sau khi `ST04` đã gửi email.
   - **Không sửa hành vi check-in của `VisitCheckInService` / `ST04`:** vì `FollowUpCancellationService.cancelPendingFollowUps` chỉ đặt `follow_up_cancelled_at` trên bệnh án chưa gửi nhắc (`follow_up_reminded_at IS NULL`), một lượt đọc ngây thơ chỉ nhìn `follow_up_cancelled_at IS NULL` sẽ tiếp tục hiện thẻ nhắc sau khi thú đã đi tái khám. Do đó `VisitServiceUsageService.findPendingFollowUpDate` chủ động tự dò các Visit không `CANCELLED` mới hơn của thú (từ `checked_in_at >= earliestCandidate` qua `VisitOrderApi` + `CatalogQueryApi.findServices`) và loại bỏ ứng viên nếu đã có Visit mới hơn mang dịch vụ `MedicalType.EXAM` (Visit `GROOMING` không che nhắc tái khám).
   - **Không dùng `HealthRecordService.upcomingFollowUpDate`** vì method đó bỏ qua `follow_up_cancelled_at`.
4. **Thứ tự ưu tiên & quy tắc sinh nhật:**
   - Thứ tự cố định: `VACCINE_OVERDUE` (`HIGH`, theo `dueDate ASC`) → `FOLLOW_UP_DUE` (`MEDIUM`, bỏ qua khi `AppointmentQueryApi.hasBookedMedical(petId)`) → `VACCINE_DUE_SOON` (`MEDIUM`, theo `dueDate ASC`) → `BIRTHDAY_SOON` (`LOW`, khi `birthDate != null`, lần sinh nhật kế tiếp trong `[today, today + 14 ngày]` và `ageYears >= 1`).

## Kiểm chứng & Đột biến

- BE unit (`CareReminderServiceTest`, `RecommendationServiceTest`, `VisitQueryServiceTest`): 51/51 PASS (tổng hợp sau sửa: 2/2 ở `CareReminderServiceTest`).
- BE IT (`VisitAiReadIT`, `OpenApiContractParityIT`, `RecommendationIT`): 31/31 PASS.
- FE gate (`tsc --noEmit`, `eslint`, `RecommendPage.test.tsx` 10 + `ai.mock.test.ts` 149): 159/159 PASS.
- Kiểm đột biến cô lập (`D:/Do-an/.c2-tmp/run_mut_s2.py`):

| # | Đột biến | Test đỏ đầu tiên |
|---|---|---|
| 1 | `CareReminderService`: bỏ `!appointments.hasBookedMedical(petId)` khi tạo `FOLLOW_UP_DUE` | `CareReminderServiceTest.suppressesFollowUpWhenBookedMedicalExistsAndHandlesYearWrapAndPuppyAgeZero` |
| 2 | `CareReminderService`: bỏ điều kiện `ageYears < 1` ở nhắc sinh nhật (trẻ mới sinh 0 tuổi vẫn hiện) | `CareReminderServiceTest.suppressesFollowUpWhenBookedMedicalExistsAndHandlesYearWrapAndPuppyAgeZero` |
| 3 | `CareReminderService`: đặt `birthdayReminder` trước `VACCINE_OVERDUE` | `CareReminderServiceTest.ordersByUrgencyAndNeverEmitsForbiddenMedicalOrSafetyWords` |
| 4 | `RecommendationService`: bỏ điều kiện `group == null`, vẫn trả `reminders` khi lọc nhóm | `RecommendationServiceTest.careRemindersRunOutsideCacheAndAreEmptyWhenFilteredByGroup` |


