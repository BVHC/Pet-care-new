package com.petcare.module.ai.chat;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

/**
 * Định tuyến ý định cá nhân bằng luật (BR-AI-26, 07 A6): từ khóa ý định <b>cùng với</b> dấu hiệu sở hữu. Dấu hiệu mạnh
 * (của tôi, nhà mình… hoặc tên một thú còn sống của khách) đủ một mình; dấu hiệu yếu (sắp tới, quá hạn…) chỉ đủ với lịch
 * hẹn. Câu chứa cụm chỉ giá không bao giờ là ý định cá nhân. Luật nằm ở {@code ai/ai-personal-intent.txt}.
 * <p>
 * {@code petNames} là tên các thú còn sống của khách; endpoint công khai không biết khách là ai nên truyền danh sách rỗng
 * (BR-AI-28a). Cũng dùng cho câu hỏi bệnh án (BR-AI-28b), cùng định nghĩa "dấu hiệu sở hữu mạnh".
 */
@Component
public class PersonalIntentRouter {

    private static final String RESOURCE = "ai/ai-personal-intent.txt";
    private static final String PET_MASK = "[thú]";
    private static final List<String> SECTIONS = List.of("STRONG", "WEAK", "APPOINTMENT", "VACCINATION", "PRICE",
            "RECORD", "COMMON_PET_NAMES", "PET_NAME_PREFIX", "BOARDING", "ORDER", "ORDER_STRONG",
            "PRODUCT_RECO", "PRODUCT_RECO_OWNED", "FOLLOWUP_PET");

    private final List<String> strong;
    private final List<String> weak;
    private final List<String> appointment;
    private final List<String> vaccination;
    private final List<String> price;
    private final List<String> record;
    private final List<String> commonPetNames;
    private final List<String> petNamePrefixes;
    private final List<String> boarding;
    private final List<String> order;
    private final List<String> orderStrong;
    private final List<String> productReco;
    private final List<String> productRecoOwned;
    private final List<String> followupPet;

    public PersonalIntentRouter() {
        Map<String, List<String>> rules = ResourceLines.readSections(RESOURCE, SECTIONS);
        this.strong = rules.get("STRONG");
        this.weak = rules.get("WEAK");
        this.appointment = rules.get("APPOINTMENT");
        this.vaccination = rules.get("VACCINATION");
        this.price = rules.get("PRICE");
        this.record = rules.get("RECORD");
        this.commonPetNames = rules.get("COMMON_PET_NAMES").stream().map(PhraseMatcher::norm).toList();
        this.petNamePrefixes = rules.get("PET_NAME_PREFIX");
        this.boarding = rules.get("BOARDING");
        this.order = rules.get("ORDER");
        this.orderStrong = rules.get("ORDER_STRONG");
        this.productReco = rules.get("PRODUCT_RECO");
        this.productRecoOwned = rules.get("PRODUCT_RECO_OWNED");
        this.followupPet = rules.get("FOLLOWUP_PET");
    }

    public Optional<PersonalIntent> detect(String question, List<String> petNames) {
        return detect(question, petNames, false);
    }

    public Optional<PersonalIntent> detect(String question, List<String> petNames, boolean hasActivePet) {
        if (PhraseMatcher.anyPhrase(question, price)) {
            return Optional.empty();
        }
        boolean strongSign = hasStrongSign(question, petNames)
                || (hasActivePet && PhraseMatcher.anyPhrase(question, followupPet));
        boolean weakSign = PhraseMatcher.anyPhrase(question, weak);
        if (PhraseMatcher.anyPhrase(question, appointment) && (strongSign || weakSign)) {
            return Optional.of(PersonalIntent.APPOINTMENT_UPCOMING);
        }
        if (PhraseMatcher.anyPhrase(question, vaccination) && strongSign) {
            return Optional.of(PersonalIntent.VACCINATION_SCHEDULE);
        }
        boolean asksPrice = BusinessIntents.isPrice(question);
        if (!asksPrice && PhraseMatcher.anyPhrase(question, boarding) && (strongSign || weakSign)) {
            return Optional.of(PersonalIntent.BOARDING_UPCOMING);
        }
        if (!asksPrice && PhraseMatcher.anyPhrase(question, order)
                && !PhraseMatcher.anyPhrase(question, List.of("chính sách"))
                && (strongSign || weakSign || PhraseMatcher.anyPhrase(question, orderStrong))) {
            return Optional.of(PersonalIntent.ORDER_RECENT);
        }
        if (!asksPrice && (PhraseMatcher.anyPhrase(question, productReco)
                || (PhraseMatcher.anyPhrase(question, productRecoOwned) && strongSign))) {
            return Optional.of(PersonalIntent.PRODUCT_RECOMMENDATION);
        }
        return Optional.empty();
    }

    /**
     * Câu mơ hồ (docs/adr/0157): có từ khóa lịch hẹn hoặc tiêm, không có cụm chỉ giá, nhưng luật {@link #detect} không nhận
     * vì thiếu dấu hiệu sở hữu đủ mạnh. Chỉ những câu này mới được hỏi mô hình một nhãn.
     */
    public boolean isAmbiguous(String question, List<String> petNames) {
        return (PhraseMatcher.anyPhrase(question, appointment) || PhraseMatcher.anyPhrase(question, vaccination))
                && !PhraseMatcher.anyPhrase(question, price) && detect(question, petNames).isEmpty();
    }

    /** BR-AI-28b: hỏi bệnh án, đơn thuốc, kết quả xét nghiệm của thú mình (dấu hiệu sở hữu mạnh hoặc tên thú). */
    public boolean isMedicalRecordQuestion(String question, List<String> petNames) {
        return PhraseMatcher.anyPhrase(question, record) && hasStrongSign(question, petNames);
    }

    /**
     * Các tên thú còn sống được nhắc trong câu. Tên trùng từ thông dụng (Vàng, Mít…) chỉ tính khi đi sau bé / con / chú /
     * em; đứng một mình ("giá vàng hôm nay") thì không.
     */
    public List<String> mentionedPetNames(String question, List<String> petNames) {
        return petNames.stream().filter(name -> !nameSpans(question, name).isEmpty()).toList();
    }

    /**
     * Thay tên các thú của khách bằng {@code [thú]} (BR-AI-12b, ADR-0122) đúng ở những chỗ {@link #mentionedPetNames} coi
     * là "đã nhắc": tên trùng từ thông dụng chỉ bị che sau bé / con / chú / em (giữ tiền tố), dạng bỏ dấu của tên từ 2 âm
     * tiết trở lên cũng bị che. Gọi SAU khi định tuyến (cần tên thú để nhận ý định), TRƯỚC khi nhúng và gọi LLM. Trả về
     * dạng NFC của câu.
     */
    public String maskPetNames(String text, List<String> petNames) {
        List<int[]> spans = petNames.stream().flatMap(name -> nameSpans(text, name).stream())
                .sorted(Comparator.<int[]>comparingInt(span -> span[0]).thenComparing(span -> span[0] - span[1])).toList();
        String nfc = PhraseMatcher.nfc(text);
        StringBuilder masked = new StringBuilder();
        int copied = 0;
        for (int[] span : spans) {
            if (span[0] < copied) {
                continue;
            }
            masked.append(nfc, copied, span[0]).append(PET_MASK);
            copied = span[1];
        }
        return masked.append(nfc, copied, nfc.length()).toString();
    }

    private boolean hasStrongSign(String question, List<String> petNames) {
        return PhraseMatcher.anyPhrase(question, strong) || !mentionedPetNames(question, petNames).isEmpty();
    }

    private List<int[]> nameSpans(String question, String petName) {
        String name = PhraseMatcher.norm(petName);
        if (!commonPetNames.contains(name)) {
            return PhraseMatcher.spans(question, name);
        }
        return PhraseMatcher.spansAfterPrefix(question, petNamePrefixes, name);
    }
}
