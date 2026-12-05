package com.petcare.module.identity.api;

import static com.petcare.module.identity.api.ConfigValueType.BOOL;
import static com.petcare.module.identity.api.ConfigValueType.DECIMAL;
import static com.petcare.module.identity.api.ConfigValueType.INT;
import static com.petcare.module.identity.api.ConfigValueType.TIME;

/**
 * Owner: identity (QT) · BE-1. Danh mục đầy đủ tham số [CFG] (BR-QT-13), mỗi hằng số là một dòng
 * {@code system_configs} do {@code V2__seed_system_configs.sql} seed (docs/adr/0004). Lúc khởi động
 * {@code SystemConfigService} kiểm tra DB có đủ mọi hằng số, đúng kiểu, giá trị trong min–max; sai thì app dừng.
 * Thêm tham số = thêm hằng số + migration seed. Không hard-code số [CFG] trong code nghiệp vụ (convention 06).
 */
public enum ConfigKey {

    // TK, QT
    PASSWORD_MIN_LENGTH("password.min_length", INT),                       // BR-TK-03
    OTP_CODE_LENGTH("otp.code_length", INT),                               // BR-TK-05
    OTP_TTL_MINUTES("otp.ttl_minutes", INT),                               // BR-TK-05
    OTP_MAX_FAILED_ATTEMPTS("otp.max_failed_attempts", INT),               // BR-TK-06
    OTP_RESEND_INTERVAL_SECONDS("otp.resend_interval_seconds", INT),       // BR-TK-07
    OTP_MAX_SENDS_PER_WINDOW("otp.max_sends_per_window", INT),             // BR-TK-07
    OTP_SEND_WINDOW_MINUTES("otp.send_window_minutes", INT),               // BR-TK-07
    ACCOUNT_PENDING_TTL_HOURS("account.pending_ttl_hours", INT),           // BR-TK-08
    LOGIN_MAX_FAILED_ATTEMPTS("login.max_failed_attempts", INT),           // BR-TK-09
    LOGIN_FAILED_WINDOW_MINUTES("login.failed_window_minutes", INT),       // BR-TK-09
    LOGIN_LOCK_MINUTES("login.lock_minutes", INT),                         // BR-TK-09
    ADDRESS_MAX_PER_CUSTOMER("address.max_per_customer", INT),             // BR-TK-18
    VET_BIO_MAX_LENGTH("vet.bio_max_length", INT),                         // BR-TK-20
    AUDIT_RETENTION_YEARS("audit.retention_years", INT),                   // BR-QT-16
    SESSION_TTL_HOURS("session.ttl_hours", INT),                           // docs/adr/0003
    SESSION_ACCESS_TTL_MINUTES("session.access_ttl_minutes", INT),         // docs/adr/0091, BR-TN-06

    // LH
    APPOINTMENT_MIN_LEAD_HOURS("appointment.min_lead_hours", INT),                     // BR-LH-04
    APPOINTMENT_MAX_ADVANCE_DAYS("appointment.max_advance_days", INT),                 // BR-LH-04
    APPOINTMENT_MAX_BOOKED_PER_PET("appointment.max_booked_per_pet", INT),             // BR-LH-05
    APPOINTMENT_RESCHEDULE_MIN_LEAD_HOURS("appointment.reschedule_min_lead_hours", INT), // BR-LH-06
    APPOINTMENT_MAX_RESCHEDULES("appointment.max_reschedules", INT),                   // BR-LH-06
    APPOINTMENT_LATE_CANCEL_HOURS("appointment.late_cancel_hours", INT),               // BR-LH-07, BR-LH-06
    APPOINTMENT_NO_SHOW_AFTER_MINUTES("appointment.no_show_after_minutes", INT),       // BR-LH-08, BR-TN-03
    APPOINTMENT_REMINDER_HOURS_BEFORE("appointment.reminder_hours_before", INT),       // BR-LH-12
    BOOKING_RESTRICTION_VIOLATION_THRESHOLD("booking_restriction.violation_threshold", INT), // BR-LH-09
    BOOKING_RESTRICTION_WINDOW_DAYS("booking_restriction.window_days", INT),           // BR-LH-09
    BOOKING_RESTRICTION_DURATION_DAYS("booking_restriction.duration_days", INT),       // BR-LH-09

    // TN, KB
    VISIT_CHECK_IN_EARLY_MINUTES("visit.check_in_early_minutes", INT),     // BR-TN-02
    VISIT_LATE_PRIORITY_MINUTES("visit.late_priority_minutes", INT),       // BR-TN-03
    MEDICAL_RECORD_FOLLOW_UP_MAX_DAYS("medical_record.follow_up_max_days", INT), // BR-KB-06

    // LT
    BOARDING_MIN_NIGHTS("boarding.min_nights", INT),                       // BR-LT-02
    BOARDING_MAX_NIGHTS("boarding.max_nights", INT),                       // BR-LT-02
    BOARDING_OVERDUE_HOLD_NIGHTS("boarding.overdue_hold_nights", INT),     // BR-LT-03
    BOARDING_MIN_LEAD_DAYS("boarding.min_lead_days", INT),                 // BR-LT-04
    BOARDING_MAX_ADVANCE_DAYS("boarding.max_advance_days", INT),           // BR-LT-04
    BOARDING_CHECKOUT_TIME("boarding.checkout_time", TIME),                // BR-LT-04
    BOARDING_LATE_CANCEL_HOURS("boarding.late_cancel_hours", INT),         // BR-LT-06
    BOARDING_OVERDUE_CARE_TASK_DAYS("boarding.overdue_care_task_days", INT),           // BR-LT-10
    BOARDING_OVERDUE_MANAGER_ALERT_DAYS("boarding.overdue_manager_alert_days", INT),   // BR-LT-10
    BOARDING_CAPACITY_WARNING_DAYS("boarding.capacity_warning_days", INT), // BR-LT-10
    CARE_LOG_MIN_PER_DAY("care_log.min_per_day", INT),                     // BR-LT-11
    CARE_LOG_MAX_PHOTOS("care_log.max_photos", INT),                       // BR-LT-11
    CARE_LOG_EDIT_WINDOW_MINUTES("care_log.edit_window_minutes", INT),     // BR-LT-11

    // BH, TG
    ORDER_PENDING_ALERT_DAYS("order.pending_alert_days", INT),             // BR-BH-05
    CASHIER_SHIFT_AUTO_CLOSE_GRACE_MINUTES("cashier_shift.auto_close_grace_minutes", INT), // BR-TG-05

    // KO
    STOCK_EXPIRY_WARNING_DAYS("stock.expiry_warning_days", INT),           // BR-KO-07

    // DG
    FEEDBACK_MAX_PER_DAY("feedback.max_per_day", INT),                     // BR-DG-01
    FEEDBACK_RETENTION_DAYS("feedback.retention_days", INT),               // BR-DG-05 (V51, docs/adr/0122)

    // NS — nhân sự (docs/02 BR-NS-04, BR-NS-07, BR-NS-12, docs/adr/0113, 0123; V40, V61)
    WORKFORCE_REQUEST_LEAD_HOURS("workforce.request_lead_hours", INT),     // BR-NS-04
    WORKFORCE_ABSENCE_REPORT_MAX_DAYS("workforce.absence_report_max_days", INT), // BR-NS-07
    WORKFORCE_WEEKLY_REQUIRED_SHIFTS("workforce.weekly_required_shifts", INT), // BR-NS-12 (V61, docs/adr/0123)

    // AI (docs/07 §4.6, docs/adr/0110; V35). Tên có ba đoạn <nhóm>.<mục>.<tên>
    AI_CHAT_MAX_QUESTION_CHARS("ai.chat.max_question_chars", INT),                       // BR-AI-08
    AI_CHAT_MAX_PREVIOUS_QUESTIONS("ai.chat.max_previous_questions", INT),               // BR-AI-08
    AI_RETRIEVAL_TOP_K("ai.retrieval.top_k", INT),                                       // BR-AI-04
    AI_RETRIEVAL_MIN_SIMILARITY("ai.retrieval.min_similarity", DECIMAL),                 // BR-AI-04
    AI_LLM_TIMEOUT_SECONDS("ai.llm.timeout_seconds", INT),                               // BR-AI-10
    AI_PERSONAL_APPOINTMENTS_LIMIT("ai.personal.appointments_limit", INT),               // BR-AI-27
    AI_INDEX_CATALOG_SYNC_MINUTES("ai.index.catalog_sync_minutes", INT),                 // ST22
    AI_RECO_WEIGHT_ATTR("ai.reco.weight_attr", DECIMAL),                                 // BR-AI-21
    AI_RECO_WEIGHT_COPURCHASE("ai.reco.weight_copurchase", DECIMAL),                     // BR-AI-40 (V71, docs/adr/0169)
    AI_RECO_WEIGHT_HISTORY("ai.reco.weight_history", DECIMAL),                           // BR-AI-21
    AI_RECO_WEIGHT_POPULARITY("ai.reco.weight_popularity", DECIMAL),                     // BR-AI-21
    AI_RECO_MAX_PER_GROUP("ai.reco.max_per_group", INT),                                 // BR-AI-21
    AI_RECO_CACHE_MINUTES("ai.reco.cache_minutes", INT),                                 // BR-AI-23
    AI_RECO_COPURCHASE_MIN_SUPPORT("ai.reco.copurchase_min_support", INT),               // BR-AI-40 (V71, docs/adr/0169)
    AI_RECO_DEFAULT_GROOM_INTERVAL_DAYS("ai.reco.default_groom_interval_days", INT),     // 07 §7.3
    AI_RECO_DEFAULT_PRODUCT_INTERVAL_DAYS("ai.reco.default_product_interval_days", INT), // 07 §7.3
    AI_RECO_DISMISS_DAYS("ai.reco.dismiss_days", INT),                                   // BR-AI-38 (V70, docs/adr/0167)
    AI_RECO_EVENT_RETENTION_DAYS("ai.reco.event_retention_days", INT),                   // BR-AI-38, ST25 (V70, docs/adr/0167)
    AI_RECO_SENIOR_AGE_YEARS_DOG("ai.reco.senior_age_years_dog", INT),                   // 07 §7.3, Q3
    AI_RECO_SENIOR_AGE_YEARS_CAT("ai.reco.senior_age_years_cat", INT),                   // 07 §7.3, Q3
    AI_RECO_SENIOR_AGE_YEARS_OTHER("ai.reco.senior_age_years_other", INT),               // 07 §7.3, Q3
    AI_LOG_RETENTION_DAYS("ai.log.retention_days", INT),                                 // BR-AI-24
    AI_CHAT_GENERAL_KNOWLEDGE_ENABLED("ai.chat.general_knowledge_enabled", BOOL),        // BR-AI-33 (V52, docs/adr/0136)
    AI_CHAT_BUSINESS_INTENT_ENABLED("ai.chat.business_intent_enabled", BOOL),            // BR-AI-31 (V53, docs/adr/0134)
    AI_CHAT_PET_CONTEXT_ENABLED("ai.chat.pet_context_enabled", BOOL),                    // BR-AI-32 (V56, docs/adr/0135)
    AI_CHAT_OPEN_DOMAIN_ENABLED("ai.chat.open_domain_enabled", BOOL),                    // BR-AI-33 chế độ mở (V57, docs/adr/0136)
    AI_CHAT_INTENT_LLM_ENABLED("ai.chat.intent_llm_enabled", BOOL),                      // BR-AI-26 câu mơ hồ hỏi mô hình (V67, docs/adr/0157)
    AI_CHAT_GUARD_LLM_CHECK_ENABLED("ai.chat.guard_llm_check_enabled", BOOL),            // từ khóa cấp cứu / y khoa hỏi mô hình xác nhận (V72, docs/adr/0171)
    AI_INGEST_MAX_FILE_KB("ai.ingest.max_file_kb", INT),                                 // BR-AI-29 (V59, docs/adr/0147)

    // BH online, TG online, bình luận (docs/08 §G, docs/adr/0117; V44, V45, V48; trả hàng bỏ ở V66, ADR-0156)
    SHOP_PAYMENT_WINDOW_HOURS("shop.payment_window_hours", INT),         // BR-BH-12
    SHOP_AUTO_CONFIRM_DAYS("shop.auto_confirm_days", INT),               // BR-BH-12
    SHOP_MAX_REDELIVERY("shop.max_redelivery", INT),                     // BR-BH-11
    PAYMENT_TXN_TTL_MINUTES("payment.txn_ttl_minutes", INT),             // BR-TG-09
    CONTENT_COMMENT_PER_HOUR("content.comment_per_hour", INT),           // BR-BV-08

    // TB
    REMINDER_VACCINE_DAYS_BEFORE("reminder.vaccine_days_before", INT),     // BR-TB-01
    REMINDER_VACCINE_OVERDUE_DAYS("reminder.vaccine_overdue_days", INT),   // BR-TB-04
    REMINDER_FOLLOW_UP_DAYS_BEFORE("reminder.follow_up_days_before", INT), // BR-TB-06

    // BC
    REPORT_MAX_PERIOD_MONTHS("report.max_period_months", INT),             // BR-BC-01
    REPORT_REVACCINATION_GRACE_DAYS("report.revaccination_grace_days", INT); // BR-BC-04

    private final String key;
    private final ConfigValueType type;

    ConfigKey(String key, ConfigValueType type) {
        this.key = key;
        this.type = type;
    }

    /** {@code system_configs.key}, dạng {@code <nhóm>.<tên>} (convention 03). */
    public String key() {
        return key;
    }

    public ConfigValueType type() {
        return type;
    }
}
