package com.petcare.module.ai.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.module.ai.dto.ItemType;
import com.petcare.module.ai.dto.RecoEventInput;
import com.petcare.module.ai.dto.RecoEventType;
import com.petcare.module.ai.dto.RecoGroup;
import com.petcare.module.ai.dto.RecoStatsResponse;
import com.petcare.module.ai.dto.RecoStatsRow;
import com.petcare.module.ai.dto.RecordRecoEventsRequest;
import com.petcare.module.ai.exception.ProfileValidationException;
import com.petcare.module.ai.repository.AiRecoEventRepository;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.PetQueryApi;
import com.petcare.module.customer.api.PetQueryApi.PetSummary;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;

/**
 * Ghi nhận phản hồi gợi ý và thống kê hiệu quả UC92 (ai-v1 #15, #16; BR-AI-38; docs/adr/0167).
 */
@Service
public class RecoEventService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int RATE_SCALE = 4;

    private final AiRecoEventRepository events;
    private final CustomerQueryApi customers;
    private final PetQueryApi pets;
    private final SystemConfigApi config;
    private final ObjectMapper json;
    private final Clock clock;

    public RecoEventService(AiRecoEventRepository events, CustomerQueryApi customers, PetQueryApi pets,
            SystemConfigApi config, ObjectMapper json, Clock clock) {
        this.events = events;
        this.customers = customers;
        this.pets = pets;
        this.config = config;
        this.json = json;
        this.clock = clock;
    }

    /** ai-v1 #15. Khử trùng lặp SHOWN theo (thú, mục, ngày giờ VN). */
    @Transactional
    public void recordEvents(Long accountId, RecordRecoEventsRequest request) {
        String version = request.algorithmVersion() == null ? "" : request.algorithmVersion().strip();
        if (version.isEmpty()) {
            throw new ProfileValidationException("algorithmVersion không được để trống");
        }
        validateBatch(request.events());

        Long customerId = customers.findCustomerIdByAccountId(accountId).orElse(null);
        PetSummary pet = pets.findPetForShare(request.petId())
                .filter(p -> customerId != null && customerId.equals(p.customerId()))
                .orElseThrow(() -> new ResourceNotFoundException("thú cưng", request.petId()));
        if (pet.deceased()) {
            throw new BusinessRuleViolationException("BR-KH-05", "Thú cưng đã mất, không ghi nhận sự kiện gợi ý");
        }

        LocalDate today = LocalDate.now(clock);
        Instant now = clock.instant();
        String weightsJson = toJson(request.weights(), "{}");
        for (RecoEventInput input : request.events()) {
            BigDecimal normalizedScore = normalizeScore(input.score());
            String reasonsJson = toJson(input.reasonCodes() == null ? List.of() : input.reasonCodes(), "[]");
            events.insertEvent(customerId, pet.petId(), input.group(), input.itemType(), input.itemId(),
                    input.eventType(), today, normalizedScore, reasonsJson, version, weightsJson, now);
        }
    }

    /** Danh sách {@code SERVICE:<id>} / {@code PRODUCT:<id>} đang bị ẩn cho thú theo [CFG] {@code ai.reco.dismiss_days}. */
    public Set<String> findDismissedItems(Long petId, Instant now) {
        int days = config.getInt(ConfigKey.AI_RECO_DISMISS_DAYS);
        return events.findDismissedKeys(petId, now.minus(days, ChronoUnit.DAYS));
    }

    /** Điểm thưởng nhẹ (+2 CLICKED, +4 ADDED_TO_CART) trong 30 ngày gần nhất cho từng {@code <TYPE>:<id>}. */
    public Map<String, Integer> findEngagedBonusPoints(Long petId, Instant now) {
        return events.findEngagedBonusPoints(petId, now.minus(30, ChronoUnit.DAYS));
    }

    /** ai-v1 #16 — chỉ đọc thống kê theo nhóm và phiên bản thuật toán. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RecoStatsResponse stats(int days) {
        Instant to = clock.instant();
        Instant from = to.minus(days, ChronoUnit.DAYS);
        List<RecoStatsRow> rows = events.aggregateStats(from, to).stream()
                .map(raw -> new RecoStatsRow(
                        raw.group(),
                        raw.algorithmVersion(),
                        raw.shown(),
                        raw.clicked(),
                        raw.dismissed(),
                        raw.addedToCart(),
                        rate(raw.clicked(), raw.shown()),
                        rate(raw.dismissed(), raw.shown()),
                        raw.group() == RecoGroup.PRODUCT ? rate(raw.addedToCart(), raw.shown()) : BigDecimal.ZERO))
                .toList();
        return new RecoStatsResponse(days, from, to, rows);
    }

    private void validateBatch(List<RecoEventInput> batch) {
        for (RecoEventInput item : batch) {
            boolean productGroup = item.group() == RecoGroup.PRODUCT;
            boolean productType = item.itemType() == ItemType.PRODUCT;
            if (productGroup != productType) {
                throw new ProfileValidationException("Nhóm gợi ý và loại mục không khớp");
            }
            if (item.eventType() == RecoEventType.ADDED_TO_CART && !productType) {
                throw new BusinessRuleViolationException("BR-AI-38", "ADDED_TO_CART chỉ áp dụng cho sản phẩm");
            }
            // Kiểm khoảng bằng compareTo trước khi setScale để tránh DoS với số mũ lớn (D081).
            if (item.score() != null
                    && (item.score().compareTo(BigDecimal.ZERO) < 0 || item.score().compareTo(HUNDRED) > 0)) {
                throw new ProfileValidationException("score phải từ 0 đến 100");
            }
        }
    }

    private static BigDecimal normalizeScore(BigDecimal score) {
        if (score == null) {
            return null;
        }
        // Số cực nhỏ (vd 1e-100000000, D081) luôn < 0.01 -> 0.0; tránh gọi setScale(1) gây BigInteger.pow(scale) treo CPU.
        if (score.signum() == 0 || (long) score.precision() - (long) score.scale() <= -2) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return score.setScale(1, RoundingMode.HALF_UP);
    }

    private static BigDecimal rate(long numerator, long shown) {
        if (shown <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(shown), RATE_SCALE, RoundingMode.HALF_UP)
                .stripTrailingZeros();
    }

    private String toJson(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Không tuần tự hóa được dữ liệu sự kiện gợi ý", e);
        }
    }
}
