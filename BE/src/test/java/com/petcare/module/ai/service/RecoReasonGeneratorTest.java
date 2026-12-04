package com.petcare.module.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.petcare.module.ai.dto.ReasonCode;
import com.petcare.module.ai.dto.ReasonRef;
import com.petcare.module.customer.api.Species;

/**
 * Dựng mã lý do có cấu trúc và câu mẫu tiếng Việt khớp nguyên văn (BR-AI-22, BR-AI-37, docs/adr/0166).
 */
class RecoReasonGeneratorTest {

    @Test
    void everyReasonCodeRendersExactVietnameseSentenceFromParams() {
        record Case(ReasonRef ref, String expected) {
        }
        List<Case> cases = List.of(
                new Case(RecoReasonGenerator.generic(), "Phù hợp chung"),
                new Case(RecoReasonGenerator.speciesMatch(Species.DOG), "Phù hợp với chó"),
                new Case(RecoReasonGenerator.ageRange(12, 52), "Phù hợp độ tuổi 12–52 tuần"),
                new Case(RecoReasonGenerator.ageRange(12, null), "Phù hợp từ 12 tuần tuổi"),
                new Case(RecoReasonGenerator.ageRange(null, 24), "Phù hợp tới 24 tuần tuổi"),
                new Case(RecoReasonGenerator.weightRange(new BigDecimal("1.50"), new BigDecimal("8")),
                        "Phù hợp cân nặng 1,5–8 kg"),
                new Case(RecoReasonGenerator.weightRange(new BigDecimal("2"), null), "Phù hợp từ 2 kg"),
                new Case(RecoReasonGenerator.weightRange(null, new BigDecimal("10.5")), "Phù hợp tới 10,5 kg"),
                new Case(RecoReasonGenerator.breedMatch(" poodle "), "Phù hợp giống poodle"),
                new Case(RecoReasonGenerator.kennelMaxWeight(new BigDecimal("12.50")), "Chuồng dành cho thú tới 12,5 kg"),
                new Case(RecoReasonGenerator.serviceDue(40), "Đã 40 ngày kể từ lần dùng gần nhất"),
                new Case(RecoReasonGenerator.serviceRecent(5), "Đã dùng cách đây 5 ngày"),
                new Case(RecoReasonGenerator.usedOtherGrooming(), "Bé từng dùng dịch vụ thẩm mỹ khác"),
                new Case(RecoReasonGenerator.stayedSameKennel(), "Bé từng ở loại chuồng này"),
                new Case(RecoReasonGenerator.stayedBefore(), "Bé từng lưu trú tại cửa hàng"),
                new Case(RecoReasonGenerator.productDue(45), "Đã 45 ngày kể từ lần mua gần nhất, đến lúc mua lại"),
                new Case(RecoReasonGenerator.sameCategory(), "Bạn từng mua sản phẩm cùng danh mục"),
                new Case(RecoReasonGenerator.coPurchase(12L, "Hạt Royal Canin"), "Khách mua Hạt Royal Canin thường mua thêm"),
                new Case(RecoReasonGenerator.cohortPopular("chó con"), "Nhiều chủ chó con chọn"),
                new Case(RecoReasonGenerator.recentlyPopular(), "Được nhiều khách mua gần đây"));

        assertThat(cases).extracting(c -> c.ref().code()).containsAll(List.of(ReasonCode.values()));
        for (Case c : cases) {
            assertThat(RecoReasonGenerator.render(c.ref())).isEqualTo(c.expected());
        }
    }
}

