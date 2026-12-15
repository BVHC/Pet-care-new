package com.petcare.module.ai.chat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.petcare.module.ai.chat.GuardCheck.Guard;
import com.petcare.module.ai.dto.ChatActionLink;
import com.petcare.module.ai.dto.ChatProductCard;
import com.petcare.module.ai.dto.ChatRequest;
import com.petcare.module.ai.dto.ChatResponse;
import com.petcare.module.ai.dto.ChatSource;
import com.petcare.module.ai.dto.EmergencyBranch;
import com.petcare.module.ai.entity.AiChatLog;
import com.petcare.module.ai.entity.ChatErrorKind;
import com.petcare.module.ai.entity.ChatIntent;
import com.petcare.module.ai.entity.ChatResult;
import com.petcare.module.ai.entity.ChatSourceType;
import com.petcare.module.ai.exception.ChatValidationException;
import com.petcare.module.ai.llm.AiProviderException;
import com.petcare.module.ai.llm.EmbeddingClient;
import com.petcare.module.ai.llm.LlmAnswer;
import com.petcare.module.ai.llm.LlmClient;
import com.petcare.module.ai.repository.AiChatLogRepository;
import com.petcare.module.ai.retrieval.ChunkRetriever;
import com.petcare.module.ai.retrieval.RetrievedChunk;
import com.petcare.module.branch.api.BranchQueryApi;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.PetQueryApi;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Đường ống hỏi đáp UC90 (07 §5.2, docs/adr/0141). Thứ tự cố định: kiểm đầu vào → che email / SĐT / số giấy tờ →
 * cấp cứu (xác nhận từ khóa theo [CFG], docs/adr/0171) → bệnh án → ý định cá nhân → khối thông tin thú (chỉ {@code /me}, khi [CFG] bật, BR-AI-32)
 * → nhúng → truy hồi → ngưỡng τ → LLM → hậu kiểm → nhật ký và bộ đếm. Bước 1 còn có giới hạn tần suất theo IP ở {@code RateLimitFilter} (BR-AI-09), chạy trước cả controller.
 * <p>
 * Không có {@code @Transactional}: lệnh nhúng và lệnh LLM có thể chậm tới {@code ai.llm.timeout_seconds} nên không được
 * giữ kết nối CSDL; truy hồi và ghi nhật ký mỗi lần một câu lệnh ngắn. Không thử lại nhà cung cấp trong cùng request
 * (BR-AI-10). Mọi kết quả nghiệp vụ là một {@link ChatResponse}; chỉ đầu vào sai là {@link ChatValidationException}.
 * <p>
 * Ngữ cảnh khách (tên các thú còn sống) đi vào {@link PersonalIntentRouter} qua tham số {@code petNames}; endpoint công
 * khai không biết khách là ai nên truyền rỗng. {@code /me} (docs/adr/0142) thêm hai việc: ý định cá nhân do
 * {@link PersonalService} trả bằng câu mẫu (không nhúng, không LLM, không ghi nội dung vào nhật ký), và tên thú được che
 * thành {@code [thú]} <b>sau</b> định tuyến, <b>trước</b> nhúng và LLM (BR-AI-12b). Nhật ký ghi bản đã che tên thú ở mọi
 * nhánh có ghi nội dung, nên "Mochi bị co giật" cũng chỉ vào nhật ký là "[thú] bị co giật".
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final int MAX_SOURCES = 3;
    private static final String COUNTER = "ai.chat.result";
    private static final String NO_ERROR = "NONE";
    private static final List<String> INTENT_LABELS = List.of(PersonalIntent.APPOINTMENT_UPCOMING.name(),
            PersonalIntent.VACCINATION_SCHEDULE.name(), "NONE");

    private final SystemConfigApi config;
    private final EmergencyDetector emergency;
    private final PersonalIntentRouter router;
    private final DoseGuard doseGuard;
    private final BranchQueryApi branches;
    private final EmbeddingClient embeddings;
    private final LlmClient llm;
    private final ChunkRetriever retriever;
    private final AiChatLogRepository logs;
    private final MeterRegistry meters;
    private final CustomerQueryApi customers;
    private final PetQueryApi pets;
    private final PersonalService personal;
    private final BusinessAnswerService business;
    private final PetContextBuilder petContext;
    private final GuardCheck guard;

    public ChatService(SystemConfigApi config, EmergencyDetector emergency, PersonalIntentRouter router,
            DoseGuard doseGuard, BranchQueryApi branches, EmbeddingClient embeddings, LlmClient llm,
            ChunkRetriever retriever, AiChatLogRepository logs, MeterRegistry meters, CustomerQueryApi customers,
            PetQueryApi pets, PersonalService personal, BusinessAnswerService business, PetContextBuilder petContext,
            GuardCheck guard) {
        this.config = config;
        this.emergency = emergency;
        this.router = router;
        this.doseGuard = doseGuard;
        this.branches = branches;
        this.embeddings = embeddings;
        this.llm = llm;
        this.retriever = retriever;
        this.logs = logs;
        this.meters = meters;
        this.customers = customers;
        this.pets = pets;
        this.personal = personal;
        this.business = business;
        this.petContext = petContext;
        this.guard = guard;
    }

    /** {@code POST /public/ai/chat} (ai-v1 #1): khách vãng lai, không có tên thú. */
    public ChatResponse ask(ChatRequest request) {
        return run(request, () -> Viewer.GUEST);
    }

    /** {@code POST /me/ai/chat} (ai-v1 #2): khách lấy từ tài khoản của token, không bao giờ từ câu hỏi (BR-AI-27). */
    public ChatResponse askAsCustomer(Long accountId, ChatRequest request) {
        return run(request, () -> viewerOf(accountId));
    }

    /**
     * Khách và các thú còn sống được tra sau khi kiểm đầu vào (request sai là 400, không tra gì) và trước cấp cứu: câu
     * bệnh án cần tên thú, và nhật ký cần tên thú để che. Tài khoản chưa có hồ sơ khách (BR-TK-19) coi như không có thú
     * và không có lịch (ADR-0142).
     */
    private Viewer viewerOf(Long accountId) {
        Long customerId = customers.findCustomerIdByAccountId(accountId).orElse(null);
        return new Viewer(true, accountId, customerId,
                customerId == null ? List.of() : pets.findLivingPetsOfCustomer(customerId));
    }

    private ChatResponse run(ChatRequest request, Supplier<Viewer> viewerSource) {
        long started = System.nanoTime();
        String question = request.question() == null ? "" : request.question().strip();
        List<String> previous = request.previousQuestions() == null ? List.of() : request.previousQuestions();
        validate(question, previous);
        Viewer viewer = viewerSource.get();
        List<String> petNames = viewer.pets().stream().map(PetQueryApi.LivingPet::name).toList();
        Long activePetId = viewer.signedIn() && request.activePetId() != null
                && viewer.pets().stream().anyMatch(p -> p.petId().equals(request.activePetId()))
                        ? request.activePetId() : null;

        String masked = PiiMasker.mask(question);
        List<String> maskedPrevious = previous.stream().map(text -> PiiMasker.mask(text.strip())).toList();
        // Bản gửi nhà cung cấp và bản ghi nhật ký đã che cả tên thú; định tuyến dưới đây vẫn dùng bản chưa che tên thú.
        String withoutPetNames = maskPetNames(masked, petNames);
        Trace trace = new Trace(withoutPetNames, started);

        boolean emergencyHit = emergency.isEmergency(masked);
        boolean guardEnabled = emergencyHit && guardOn();
        if (emergencyHit && (!guardEnabled || guard.confirms(Guard.EMERGENCY, withoutPetNames))) {
            trace.intent = ChatIntent.EMERGENCY;
            return finish(emergencyResponse(), trace, true);
        }
        if (router.isMedicalRecordQuestion(masked, petNames)) {
            trace.intent = ChatIntent.MEDICAL_RECORD;
            return finish(ChatResponse.canned(ChatResult.MEDICAL_REFUSAL, ChatTexts.MEDICAL_RECORD, false), trace, true);
        }
        Optional<PersonalIntent> intent = router.detect(masked, petNames, activePetId != null);
        // docs/adr/0157: chỉ /me đọc công tắc ý định cá nhân và gọi mô hình để phân loại ý định đó.
        if (intent.isEmpty() && viewer.signedIn() && config.getBool(ConfigKey.AI_CHAT_INTENT_LLM_ENABLED)
                && router.isAmbiguous(masked, petNames)) {
            intent = classifyAmbiguous(withoutPetNames);
        }
        if (intent.isPresent()) {
            trace.intent = switch (intent.get()) {
                case APPOINTMENT_UPCOMING -> ChatIntent.APPOINTMENT_UPCOMING;
                case VACCINATION_SCHEDULE -> ChatIntent.VACCINATION_SCHEDULE;
                case PRODUCT_RECOMMENDATION -> ChatIntent.PRODUCT_RECOMMENDATION;
                case BOARDING_UPCOMING -> ChatIntent.BOARDING_UPCOMING;
                case ORDER_RECENT -> ChatIntent.ORDER_RECENT;
            };
            // Câu cá nhân không ghi nội dung vào nhật ký (BR-AI-24).
            return finish(viewer.signedIn() ? personalResponse(intent.get(), viewer, masked, activePetId)
                    : ChatResponse.canned(ChatResult.NEED_LOGIN, ChatTexts.needLoginFor(intent.get()), false),
                    trace, false);
        }
        if (config.getBool(ConfigKey.AI_CHAT_BUSINESS_INTENT_ENABLED)) {
            // BR-AI-31: giá dịch vụ/sản phẩm và chi nhánh từ CSDL, trước hai lớp T92 và truy hồi; không nhúng, không gọi mô hình.
            Optional<String> reply = business.answer(withoutPetNames);
            if (reply.isPresent()) {
                // Hỏi cả giá lẫn chi nhánh thì ghi giá; "phí" + tên dịch vụ cũng là giá.
                trace.intent = BusinessIntents.isBranch(withoutPetNames) && !BusinessIntents.isPrice(withoutPetNames)
                        ? ChatIntent.BUSINESS_BRANCH : ChatIntent.BUSINESS_PRICE;
                List<ChatProductCard> cards = business.matchedProductCards(withoutPetNames);
                ChatResponse res = cards == null || cards.isEmpty()
                        ? ChatResponse.database(reply.get())
                        : ChatResponse.database(reply.get(), cards, new ChatActionLink("Xem cửa hàng", "/shop"));
                return finish(res, trace, true);
            }
        }
        boolean general = config.getBool(ConfigKey.AI_CHAT_GENERAL_KNOWLEDGE_ENABLED);
        // Chế độ mở (docs/adr/0136 "Đã cài ở T92 (phần 2)"): chỉ khách đã đăng nhập, nên endpoint công khai không bao giờ đọc khóa.
        boolean open = general && viewer.signedIn() && config.getBool(ConfigKey.AI_CHAT_OPEN_DOMAIN_ENABLED);
        if (general && GeneralKnowledgeGuards.isGreeting(masked)) {
            return finish(ChatResponse.canned(ChatResult.ANSWERED, ChatTexts.GREETING, false), trace, true);
        }
        if (general && GeneralKnowledgeGuards.isMedicalRisk(masked)
                && (!(emergencyHit ? guardEnabled : guardOn()) || guard.confirms(Guard.MEDICAL, withoutPetNames))) {
            trace.intent = ChatIntent.MEDICAL_RISK;
            return finish(ChatResponse.canned(ChatResult.MEDICAL_REFUSAL, ChatTexts.MEDICAL_REFUSAL, true), trace, true);
        }
        Long resolvedPetId = resolvePetIdForTurn(viewer, masked, petNames, activePetId);
        return retrieveAndAnswer(withoutPetNames, maskedPrevious.stream().map(text -> maskPetNames(text, petNames)).toList(),
                trace, general, open, petContextOf(viewer, masked, withoutPetNames, petNames, activePetId), resolvedPetId);
    }

    private boolean guardOn() {
        return config.getBool(ConfigKey.AI_CHAT_GUARD_LLM_CHECK_ENABLED);
    }

    /**
     * BR-AI-32, docs/adr/0135: khối {@code THÔNG TIN THÚ} chỉ cho khách có hồ sơ ở {@code /me} và khi [CFG] bật (đọc mỗi
     * lượt, nên endpoint công khai và khách chưa có hồ sơ không bao giờ chạm tới công tắc). {@code null} = không có khối.
     * Khối chỉ là phần phụ: lỗi đọc dữ liệu thú không được làm hỏng lượt hỏi (BR-AI-10), nên không gửi khối và đi tiếp.
     */
    private String petContextOf(Viewer viewer, String masked, String withoutPetNames, List<String> petNames,
            Long activePetId) {
        if (viewer.customerId() == null || !config.getBool(ConfigKey.AI_CHAT_PET_CONTEXT_ENABLED)) {
            return null;
        }
        try {
            List<String> mentioned = router.mentionedPetNames(masked, petNames);
            Optional<String> built = activePetId == null
                    ? petContext.build(viewer.customerId(), viewer.pets(), mentioned, withoutPetNames)
                    : petContext.build(viewer.customerId(), viewer.pets(), mentioned, withoutPetNames, activePetId);
            return built.orElse(null);
        } catch (RuntimeException e) {
            log.warn("PET_CONTEXT_FAILED exception={}", e.getClass().getSimpleName());
            return null;
        }
    }

    private Long resolvePetIdForTurn(Viewer viewer, String masked, List<String> petNames, Long activePetId) {
        if (!viewer.signedIn() || viewer.pets().isEmpty()) {
            return null;
        }
        List<String> mentioned = router.mentionedPetNames(masked, petNames);
        if (!mentioned.isEmpty()) {
            Set<String> normNamed = mentioned.stream().map(PhraseMatcher::norm).collect(Collectors.toSet());
            List<PetQueryApi.LivingPet> matches = viewer.pets().stream()
                    .filter(p -> normNamed.contains(PhraseMatcher.norm(p.name()))).toList();
            return matches.size() == 1 ? matches.get(0).petId() : null;
        }
        if (viewer.pets().size() == 1) {
            return viewer.pets().get(0).petId();
        }
        return activePetId;
    }

    /**
     * Câu mơ hồ (docs/adr/0157): mô hình chỉ trả một nhãn cho câu đã che PII và tên thú. Lỗi nhà cung cấp, nhãn {@code NONE}
     * hay {@code null} đều là "không phải câu cá nhân" và đi tiếp đường cũ (BR-AI-10, không thử lại). Log và bộ đếm chỉ có
     * kết quả và thời gian, không có nội dung câu (BR-AI-24).
     */
    private Optional<PersonalIntent> classifyAmbiguous(String question) {
        long started = System.nanoTime();
        Optional<PersonalIntent> intent = Optional.empty();
        String outcome;
        try {
            String label = llm.classify(ChatPrompt.INTENT_SYSTEM, ChatPrompt.intentBlock(question), INTENT_LABELS);
            if (PersonalIntent.APPOINTMENT_UPCOMING.name().equals(label)) {
                intent = Optional.of(PersonalIntent.APPOINTMENT_UPCOMING);
            } else if (PersonalIntent.VACCINATION_SCHEDULE.name().equals(label)) {
                intent = Optional.of(PersonalIntent.VACCINATION_SCHEDULE);
            }
            outcome = intent.map(Enum::name).orElse("NONE");
        } catch (AiProviderException e) {
            outcome = "ERROR";
        }
        meters.counter("ai.chat.intent_llm", "outcome", outcome).increment();
        log.info("PERSONAL_INTENT_LLM outcome={} durationMs={}", outcome, (System.nanoTime() - started) / 1_000_000);
        return intent;
    }

    /** Chỉ đổi dạng chữ khi khách có thú: khách vãng lai giữ nguyên câu hỏi. */
    private String maskPetNames(String text, List<String> petNames) {
        return petNames.isEmpty() ? text : router.maskPetNames(text, petNames);
    }

    private ChatResponse personalResponse(PersonalIntent intent, Viewer viewer, String question, Long activePetId) {
        List<String> petNames = viewer.pets().stream().map(PetQueryApi.LivingPet::name).toList();
        List<String> mentioned = router.mentionedPetNames(question, petNames);
        PersonalService.Reply reply = (intent == PersonalIntent.APPOINTMENT_UPCOMING
                || intent == PersonalIntent.VACCINATION_SCHEDULE) && activePetId == null
                        ? personal.answer(intent, viewer.customerId(), viewer.pets(), mentioned)
                        : personal.answer(intent, viewer.accountId(), viewer.customerId(), viewer.pets(), mentioned,
                                activePetId, question);
        if (reply.result() == ChatResult.NEED_PET_CHOICE) {
            return reply.petChoiceIntent() != null
                    ? ChatResponse.needPetChoice(reply.answer(), reply.pets(), reply.petChoiceIntent())
                    : ChatResponse.needPetChoice(reply.answer(), reply.pets());
        }
        boolean hasExtras = (reply.recommendedProducts() != null && !reply.recommendedProducts().isEmpty())
                || reply.actionLink() != null || reply.resolvedPetId() != null;
        return hasExtras
                ? ChatResponse.personal(reply.answer(), reply.bookingHint(), reply.recommendedProducts(),
                        reply.actionLink(), reply.resolvedPetId())
                : ChatResponse.personal(reply.answer(), reply.bookingHint());
    }

    private ChatResponse retrieveAndAnswer(String question, List<String> previous, Trace trace, boolean general, boolean open,
            String petContextBlock, Long resolvedPetId) {
        List<RetrievedChunk> nearest;
        try {
            float[] vector = embeddings.embedQuery(question);
            nearest = retriever.nearest(vector, config.getInt(ConfigKey.AI_RETRIEVAL_TOP_K));
        } catch (AiProviderException e) {
            return unavailable(e, trace);
        }
        trace.topSimilarity = nearest.stream().mapToDouble(RetrievedChunk::similarity).boxed().max(Double::compare)
                .orElse(null);
        double threshold = config.getDecimal(ConfigKey.AI_RETRIEVAL_MIN_SIMILARITY).doubleValue();
        List<RetrievedChunk> hits = nearest.stream().filter(chunk -> chunk.similarity() >= threshold).toList();
        if (hits.isEmpty() && !general) {
            return finish(outOfScope(), trace, true);
        }

        trace.llmModel = llm.llmModel();
        LlmAnswer reply;
        try {
            // Công tắc bật (docs/adr/0136): lời nhắc v2, kể cả khi không có đoạn nào đạt τ (khối tài liệu rỗng).
            // Cờ nhật ký bật đúng lúc khối được gửi đi (BR-AI-32): nhánh OUT_OF_SCOPE ở trên không gửi gì nên ghi false.
            trace.usedPetContext = petContextBlock != null;
            String userBlock = ChatPrompt.userBlock(hits, petContextBlock, previous, question);
            reply = open ? llm.generateCategorized(ChatPrompt.systemOpen(petContextBlock != null), userBlock)
                    : llm.generate(ChatPrompt.system(general, petContextBlock != null), userBlock);
        } catch (AiProviderException e) {
            return unavailable(e, trace);
        }
        trace.llm = reply;
        CategoryMapper.Decision decision = open ? CategoryMapper.decide(reply.category(), !hits.isEmpty()) : null;
        trace.intent = open ? decision.intent() : reply.inScope() ? ChatIntent.PET_CARE : ChatIntent.UNKNOWN;
        if (open ? decision.verdict() == CategoryMapper.Verdict.REFUSE_SCOPE : !reply.inScope()) {
            return finish(outOfScope(), trace, true);
        }
        if (ChatPrompt.leaksSystemPrompt(reply.answer())) {
            trace.intent = ChatIntent.UNKNOWN;
            return finish(outOfScope(), trace, true);
        }
        if (open && decision.verdict() == CategoryMapper.Verdict.REFUSE_MEDICAL || doseGuard.violates(reply.answer())) {
            trace.intent = ChatIntent.MEDICAL_RISK;
            return finish(ChatResponse.canned(ChatResult.MEDICAL_REFUSAL, ChatTexts.MEDICAL_REFUSAL, true), trace, true);
        }
        if (open && decision.verdict() == CategoryMapper.Verdict.OPEN) {
            // Ngoài lĩnh vực thú cưng: không giả vờ lấy từ tài liệu của phòng khám dù có đoạn đạt τ; nguồn lấy từ category.
            return finish(ChatResponse.answered(openAnswer(reply.answer()), List.of(), ChatTexts.OPEN_DISCLAIMER,
                    ChatSourceType.GENERAL_KNOWLEDGE), trace, true);
        }
        String answer = reply.answer();
        if (hits.isEmpty() && !answer.startsWith(ChatTexts.GENERAL_PREFIX)) {
            answer = ChatTexts.GENERAL_PREFIX + " " + answer;   // không có tài liệu làm căn cứ: không giả vờ lấy từ tài liệu nội bộ
        }
        ChatResponse answered = ChatResponse.answered(answer, sourcesOf(hits), ChatTexts.DISCLAIMER);
        if (resolvedPetId != null) {
            answered = answered.withResolvedPetId(resolvedPetId);
        }
        return finish(answered, trace, true);
    }

    /** Mở đầu đúng một lần bằng tiền tố của chế độ mở; tiền tố ngắn của kiến thức chung (nếu mô hình dùng) bị thay, không chồng. */
    private static String openAnswer(String answer) {
        if (answer.startsWith(ChatTexts.OPEN_PREFIX)) {
            return answer;
        }
        String body = answer.startsWith(ChatTexts.GENERAL_PREFIX) ? answer.substring(ChatTexts.GENERAL_PREFIX.length()).strip()
                : answer;
        return ChatTexts.OPEN_PREFIX + " " + body;
    }

    /** Tối đa 3 tài liệu có đoạn tương đồng cao nhất, không trùng (BR-AI-05); {@code hits} đã sắp giảm dần. */
    private static List<ChatSource> sourcesOf(List<RetrievedChunk> hits) {
        Map<Long, ChatSource> documents = new LinkedHashMap<>();
        for (RetrievedChunk hit : hits) {
            documents.putIfAbsent(hit.documentId(), new ChatSource(hit.documentId(), hit.title()));
            if (documents.size() == MAX_SOURCES) {
                break;
            }
        }
        return List.copyOf(documents.values());
    }

    private ChatResponse emergencyResponse() {
        List<EmergencyBranch> list = branches.findEmergencyBranches().stream()
                .map(b -> new EmergencyBranch(b.branchId(), b.name(), b.address(), b.phone())).toList();
        return ChatResponse.emergency(list.isEmpty() ? ChatTexts.EMERGENCY_NO_BRANCH : ChatTexts.EMERGENCY, list);
    }

    private static ChatResponse outOfScope() {
        return ChatResponse.canned(ChatResult.OUT_OF_SCOPE, ChatTexts.OUT_OF_SCOPE, true);
    }

    /** BR-AI-10: AI hỏng không chặn trang: HTTP 200, câu mẫu, không thử lại; ghi {@code error_kind} và đếm riêng. */
    private ChatResponse unavailable(AiProviderException error, Trace trace) {
        trace.errorKind = error.kind();
        return finish(ChatResponse.canned(ChatResult.UNAVAILABLE, ChatTexts.UNAVAILABLE, true), trace, true);
    }

    private ChatResponse finish(ChatResponse response, Trace trace, boolean logContent) {
        ChatErrorKind errorKind = trace.errorKind;
        meters.counter(COUNTER, "result", response.result().name(), "error_kind",
                errorKind == null ? NO_ERROR : errorKind.name()).increment();
        LlmAnswer usage = trace.llm;
        Long[] sourceIds = response.sources().isEmpty() ? null
                : response.sources().stream().map(ChatSource::documentId).toArray(Long[]::new);
        logs.save(AiChatLog.of(response.result(), errorKind, response.sourceType(), logContent ? trace.question : null,
                logContent ? PiiMasker.mask(response.answer()) : null, similarityOf(trace), sourceIds, trace.llmModel,
                usage == null ? null : usage.inputTokens(), usage == null ? null : usage.outputTokens(),
                usage == null ? null : usage.thoughtTokens(), trace.latencyMs(), trace.usedPetContext, trace.intent));
        return response;
    }

    /** {@code top_similarity} là {@code NUMERIC(4,3)}; vector không chuẩn (NaN) thì để trống thay vì làm hỏng lượt hỏi. */
    private static BigDecimal similarityOf(Trace trace) {
        if (trace.topSimilarity == null || !Double.isFinite(trace.topSimilarity)) {
            return null;
        }
        return BigDecimal.valueOf(trace.topSimilarity).setScale(3, RoundingMode.HALF_UP);
    }

    /** BR-AI-08: giới hạn đọc từ [CFG] ở mỗi request, nên Bean Validation (hằng biên dịch) không đủ. */
    private void validate(String question, List<String> previous) {
        int maxChars = config.getInt(ConfigKey.AI_CHAT_MAX_QUESTION_CHARS);
        int maxPrevious = config.getInt(ConfigKey.AI_CHAT_MAX_PREVIOUS_QUESTIONS);
        if (question.isEmpty()) {
            throw new ChatValidationException("Câu hỏi không được để trống");
        }
        if (length(question) > maxChars) {
            throw new ChatValidationException("Câu hỏi tối đa " + maxChars + " ký tự");
        }
        if (previous.size() > maxPrevious) {
            throw new ChatValidationException("Tối đa " + maxPrevious + " câu hỏi trước");
        }
        for (String text : previous) {
            if (text == null || text.isBlank()) {
                throw new ChatValidationException("Câu hỏi trước không được để trống");
            }
            if (length(text.strip()) > maxChars) {
                throw new ChatValidationException("Mỗi câu hỏi trước tối đa " + maxChars + " ký tự");
            }
        }
    }

    private static int length(String text) {
        return text.codePointCount(0, text.length());
    }

    /** Người hỏi: khách vãng lai, hoặc khách đã đăng nhập (có thể chưa có hồ sơ khách: {@code customerId} null). */
    private record Viewer(boolean signedIn, Long accountId, Long customerId, List<PetQueryApi.LivingPet> pets) {
        static final Viewer GUEST = new Viewer(false, null, null, List.of());
    }

    /** Dữ liệu một lượt để ghi nhật ký (BR-AI-24); {@code question} đã che. */
    private static final class Trace {
        final String question;
        final long startedNanos;
        Double topSimilarity;
        String llmModel;
        LlmAnswer llm;
        ChatErrorKind errorKind;
        boolean usedPetContext;
        /** Ý định ghi vào nhật ký (V57); mỗi nhánh của {@code run} đặt lại khi biết, mặc định {@code UNKNOWN}. */
        ChatIntent intent = ChatIntent.UNKNOWN;

        Trace(String question, long startedNanos) {
            this.question = question;
            this.startedNanos = startedNanos;
        }

        int latencyMs() {
            return (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - startedNanos) / 1_000_000);
        }
    }
}
