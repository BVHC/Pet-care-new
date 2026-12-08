package com.petcare.module.ai.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.petcare.module.ai.chat.GuardCheck.Guard;
import com.petcare.module.ai.entity.ChatErrorKind;
import com.petcare.module.ai.llm.AiProviderException;
import com.petcare.module.ai.llm.LlmClient;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class GuardCheckTest {

    private static final String QUESTION = "[thú] bị ngộ độc?";

    private final LlmClient llm = mock(LlmClient.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final GuardCheck check = new GuardCheck(llm, meters);

    @ParameterizedTest
    @CsvSource(value = {
            "EMERGENCY, NOT_EMERGENCY, false, CLEARED",
            "EMERGENCY, EMERGENCY_NOW, true, CONFIRMED",
            "MEDICAL, EDUCATIONAL, false, CLEARED",
            "MEDICAL, DIAGNOSE_OR_DOSE, true, CONFIRMED",
            "EMERGENCY, not_emergency, true, CONFIRMED",
            "EMERGENCY, NULL, true, CONFIRMED",
            "EMERGENCY, EDUCATIONAL, true, CONFIRMED",
            "MEDICAL, NOT_EMERGENCY, true, CONFIRMED"
    }, nullValues = "NULL")
    void onlyTheExactClearLabelForTheGuardLetsTheQuestionContinue(Guard guard, String label, boolean confirmed,
            String outcome) {
        when(llm.classify(anyString(), anyString(), anyList())).thenReturn(label);

        assertThat(check.confirms(guard, QUESTION)).isEqualTo(confirmed);

        verifyClassification(guard);
        assertOutcome(guard, outcome);
    }

    @ParameterizedTest
    @EnumSource(ChatErrorKind.class)
    void anyProviderErrorConfirmsTheGuardWithoutRetry(ChatErrorKind kind) {
        when(llm.classify(anyString(), anyString(), anyList())).thenThrow(new AiProviderException(kind, "Lỗi thử nghiệm"));

        assertThat(check.confirms(Guard.EMERGENCY, QUESTION)).isTrue();

        verifyClassification(Guard.EMERGENCY);
        assertOutcome(Guard.EMERGENCY, "ERROR");
    }

    private void verifyClassification(Guard guard) {
        String prompt = guard == Guard.EMERGENCY ? ChatPrompt.GUARD_EMERGENCY_SYSTEM : ChatPrompt.GUARD_MEDICAL_SYSTEM;
        List<String> labels = guard == Guard.EMERGENCY ? List.of("EMERGENCY_NOW", "NOT_EMERGENCY")
                : List.of("DIAGNOSE_OR_DOSE", "EDUCATIONAL");
        verify(llm).classify(prompt, ChatPrompt.intentBlock(QUESTION), labels);
        verifyNoMoreInteractions(llm);
    }

    private void assertOutcome(Guard guard, String outcome) {
        assertThat(meters.get("ai.chat.guard_llm").tags("guard", guard.name(), "outcome", outcome).counter().count())
                .isEqualTo(1.0);
        assertThat(meters.getMeters()).hasSize(1);
    }
}
