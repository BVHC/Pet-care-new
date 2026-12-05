package com.petcare.module.ai.chat;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.petcare.module.ai.llm.AiProviderException;
import com.petcare.module.ai.llm.LlmClient;

import io.micrometer.core.instrument.MeterRegistry;

/** Xác nhận dấu hiệu cấp cứu hoặc rủi ro y khoa trên câu đã che thông tin riêng (docs/adr/0171). */
@Component
class GuardCheck {

    enum Guard {
        EMERGENCY(ChatPrompt.GUARD_EMERGENCY_SYSTEM, "EMERGENCY_NOW", "NOT_EMERGENCY"),
        MEDICAL(ChatPrompt.GUARD_MEDICAL_SYSTEM, "DIAGNOSE_OR_DOSE", "EDUCATIONAL");

        private final String systemPrompt;
        private final String clearLabel;
        private final List<String> labels;

        Guard(String systemPrompt, String confirmLabel, String clearLabel) {
            this.systemPrompt = systemPrompt;
            this.clearLabel = clearLabel;
            this.labels = List.of(confirmLabel, clearLabel);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(GuardCheck.class);

    private final LlmClient llm;
    private final MeterRegistry meters;

    GuardCheck(LlmClient llm, MeterRegistry meters) {
        this.llm = llm;
        this.meters = meters;
    }

    boolean confirms(Guard guard, String maskedQuestion) {
        long started = System.nanoTime();
        boolean cleared = false;
        String outcome;
        try {
            String label = llm.classify(guard.systemPrompt, ChatPrompt.intentBlock(maskedQuestion), guard.labels);
            cleared = guard.clearLabel.equals(label);
            outcome = cleared ? "CLEARED" : "CONFIRMED";
        } catch (AiProviderException e) {
            outcome = "ERROR";
        }
        meters.counter("ai.chat.guard_llm", "guard", guard.name(), "outcome", outcome).increment();
        log.info("GUARD_LLM guard={} outcome={} durationMs={}", guard, outcome, (System.nanoTime() - started) / 1_000_000);
        return !cleared;
    }
}
