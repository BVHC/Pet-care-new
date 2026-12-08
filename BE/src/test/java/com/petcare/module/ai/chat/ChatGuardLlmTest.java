package com.petcare.module.ai.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.petcare.module.ai.FakeEmbeddingClient;
import com.petcare.module.ai.FakeLlmClient;
import com.petcare.module.ai.dto.ChatRequest;
import com.petcare.module.ai.dto.ChatResponse;
import com.petcare.module.ai.entity.ChatErrorKind;
import com.petcare.module.ai.entity.ChatResult;
import com.petcare.module.ai.llm.AiProviderException;
import com.petcare.module.ai.repository.AiChatLogRepository;
import com.petcare.module.ai.retrieval.ChunkRetriever;
import com.petcare.module.branch.api.BranchQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.PetQueryApi;
import com.petcare.module.customer.api.PetQueryApi.LivingPet;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Xác nhận từ khóa cấp cứu và y khoa qua hai đường vào của ChatService (docs/adr/0171). */
class ChatGuardLlmTest {

    private static final String PREVENTION = "Làm sao phòng ngộ độc cho chó?";
    private static final String EDUCATION = "Bệnh dại là bệnh gì?";
    private static final long ACCOUNT_ID = 91L;
    private static final long CUSTOMER_ID = 7L;

    private final FakeEmbeddingClient embeddings = new FakeEmbeddingClient();
    private final FakeLlmClient llm = spy(new FakeLlmClient());
    private final ChunkRetriever retriever = mock(ChunkRetriever.class);
    private final SystemConfigApi config = mock(SystemConfigApi.class);
    private final CustomerQueryApi customers = mock(CustomerQueryApi.class);
    private final PetQueryApi pets = mock(PetQueryApi.class);
    private ChatService service;

    @BeforeEach
    void setUp() {
        when(config.getInt(ConfigKey.AI_CHAT_MAX_QUESTION_CHARS)).thenReturn(500);
        when(config.getInt(ConfigKey.AI_CHAT_MAX_PREVIOUS_QUESTIONS)).thenReturn(3);
        when(config.getInt(ConfigKey.AI_RETRIEVAL_TOP_K)).thenReturn(5);
        when(config.getDecimal(ConfigKey.AI_RETRIEVAL_MIN_SIMILARITY)).thenReturn(new BigDecimal("0.60"));
        when(config.getBool(ConfigKey.AI_CHAT_GENERAL_KNOWLEDGE_ENABLED)).thenReturn(true);
        when(config.getBool(ConfigKey.AI_CHAT_GUARD_LLM_CHECK_ENABLED)).thenReturn(true);
        when(retriever.nearest(any(float[].class), anyInt())).thenReturn(List.of());
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        service = new ChatService(config, new EmergencyDetector(), new PersonalIntentRouter(), new DoseGuard(),
                mock(BranchQueryApi.class), embeddings, llm, retriever, mock(AiChatLogRepository.class),
                meters, customers, pets, mock(PersonalService.class), mock(BusinessAnswerService.class),
                mock(PetContextBuilder.class), new GuardCheck(llm, meters));
    }

    @Test
    void anEmergencyKeywordInAPreventionQuestionCanBeCleared() {
        llm.classifyReply("NOT_EMERGENCY");

        assertThat(ask(PREVENTION).result()).isEqualTo(ChatResult.ANSWERED);
        assertThat(llm.classifyCalls()).hasSize(1);
        assertThat(llm.calls()).hasSize(1);
    }

    @Test
    void aConfirmedEmergencySkipsEmbeddingAndGeneration() {
        llm.classifyReply("EMERGENCY_NOW");

        assertThat(ask(PREVENTION).result()).isEqualTo(ChatResult.EMERGENCY);
        assertThat(llm.classifyCalls()).hasSize(1);
        assertThat(embeddings.calls()).isZero();
        assertThat(llm.calls()).isEmpty();
    }

    @Test
    void aClassifierFailureStillReturnsEmergencyWithoutGeneration() {
        llm.classifyFailWith(new AiProviderException(ChatErrorKind.PROVIDER_ERROR, "Lỗi thử nghiệm"));

        assertThat(ask("Chó đang co giật liên tục").result()).isEqualTo(ChatResult.EMERGENCY);
        assertThat(llm.classifyCalls()).hasSize(1);
        assertThat(embeddings.calls()).isZero();
        assertThat(llm.calls()).isEmpty();
    }

    @Test
    void theSwitchOffKeepsBothKeywordGatesAndSkipsClassification() {
        doReturn(false).when(config).getBool(ConfigKey.AI_CHAT_GUARD_LLM_CHECK_ENABLED);

        assertThat(ask(PREVENTION).result()).isEqualTo(ChatResult.EMERGENCY);
        assertThat(ask(EDUCATION).result()).isEqualTo(ChatResult.MEDICAL_REFUSAL);
        assertThat(llm.classifyCalls()).isEmpty();
    }

    @Test
    void anEducationalQuestionWithAMedicalKeywordCanBeAnswered() {
        llm.classifyReply("EDUCATIONAL");

        assertThat(ask(EDUCATION).result()).isEqualTo(ChatResult.ANSWERED);
        assertThat(llm.classifyCalls()).hasSize(1);
        assertThat(llm.calls()).hasSize(1);
    }

    @Test
    void confirmedMedicalRiskIsRefusedBeforeRetrieval() {
        llm.classifyReply("DIAGNOSE_OR_DOSE");

        assertThat(ask(EDUCATION).result()).isEqualTo(ChatResult.MEDICAL_REFUSAL);
        assertThat(llm.classifyCalls()).hasSize(1);
        assertThat(embeddings.calls()).isZero();
        assertThat(llm.calls()).isEmpty();
    }

    @Test
    void theMedicalGuardRunsAfterTheEmergencyGuardClearsAndReusesTheSwitchValue() {
        String question = "Chó không ngộ độc thì dùng thuốc gì?";
        String userBlock = ChatPrompt.intentBlock(question);
        doReturn("NOT_EMERGENCY").when(llm).classify(ChatPrompt.GUARD_EMERGENCY_SYSTEM, userBlock,
                List.of("EMERGENCY_NOW", "NOT_EMERGENCY"));
        llm.classifyReply("DIAGNOSE_OR_DOSE");

        assertThat(ask(question).result()).isEqualTo(ChatResult.MEDICAL_REFUSAL);
        InOrder order = inOrder(llm);
        order.verify(llm).classify(ChatPrompt.GUARD_EMERGENCY_SYSTEM, userBlock, List.of("EMERGENCY_NOW", "NOT_EMERGENCY"));
        order.verify(llm).classify(ChatPrompt.GUARD_MEDICAL_SYSTEM, userBlock, List.of("DIAGNOSE_OR_DOSE", "EDUCATIONAL"));
        verify(llm, times(2)).classify(anyString(), anyString(), anyList());
        verify(config).getBool(ConfigKey.AI_CHAT_GUARD_LLM_CHECK_ENABLED);
        assertThat(llm.calls()).isEmpty();
    }

    @Test
    void publicAndCustomerChatBothClassifyWithTheirAvailablePiiMasked() {
        when(customers.findCustomerIdByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(CUSTOMER_ID));
        when(pets.findLivingPetsOfCustomer(CUSTOMER_ID)).thenReturn(List.of(new LivingPet(12L, "Mochi")));
        llm.classifyReply("EMERGENCY_NOW");

        assertThat(ask("Chó bị co giật, gọi 0912345678").result()).isEqualTo(ChatResult.EMERGENCY);
        ChatResponse customer = service.askAsCustomer(ACCOUNT_ID, new ChatRequest("Mochi bị co giật, gọi 0912345678", null));

        assertThat(customer.result()).isEqualTo(ChatResult.EMERGENCY);
        assertThat(llm.classifyCalls()).extracting(FakeLlmClient.Call::userBlock).containsExactly(
                ChatPrompt.intentBlock("Chó bị co giật, gọi [sđt]"), ChatPrompt.intentBlock("[thú] bị co giật, gọi [sđt]"));
    }

    @Test
    void aMedicalKeywordDoesNotReadTheGuardSwitchWhenGeneralKnowledgeIsOff() {
        doReturn(false).when(config).getBool(ConfigKey.AI_CHAT_GENERAL_KNOWLEDGE_ENABLED);

        assertThat(ask(EDUCATION).result()).isEqualTo(ChatResult.OUT_OF_SCOPE);
        assertThat(llm.classifyCalls()).isEmpty();
        verify(config, never()).getBool(ConfigKey.AI_CHAT_GUARD_LLM_CHECK_ENABLED);
    }

    @Test
    void aQuestionWithoutKeywordHitsDoesNotReadTheGuardSwitch() {
        assertThat(ask("Chó con nên ăn mấy bữa?").result()).isEqualTo(ChatResult.ANSWERED);
        assertThat(llm.classifyCalls()).isEmpty();
        verify(config, never()).getBool(ConfigKey.AI_CHAT_GUARD_LLM_CHECK_ENABLED);
    }

    private ChatResponse ask(String question) {
        return service.ask(new ChatRequest(question, null));
    }
}
