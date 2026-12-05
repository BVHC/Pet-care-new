package com.petcare.module.ai.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.module.ai.entity.ChatErrorKind;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.sun.net.httpserver.HttpServer;

/** Kiểm lược đồ và lỗi trên máy chủ HTTP giả của JDK, không gọi OpenAI thật. */
class OpenAiClientTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String KEY = "TEST-KEY-NOT-REAL";
    private static final List<String> LABELS = List.of("CARE", "VACCINATION_SCHEDULE");

    private final List<Recorded> requests = new CopyOnWriteArrayList<>();
    private final SystemConfigApi config = mock(SystemConfigApi.class);
    private HttpServer server;
    private volatile int status = 200;
    private volatile String body = "{}";

    record Recorded(String method, String path, String authorization, JsonNode body) {
    }

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                requests.add(new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                        exchange.getRequestHeaders().getFirst("Authorization"),
                        JSON.readTree(exchange.getRequestBody().readAllBytes())));
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        when(config.getInt(ConfigKey.AI_LLM_TIMEOUT_SECONDS)).thenReturn(5);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private OpenAiProperties props(String key) {
        return new OpenAiProperties(key, "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                "test-chat-model", "test-embedding-model");
    }

    private OpenAiClient client(String provider, String key) {
        return new OpenAiClient(new AiProperties(provider, null, null, null, null, 768), props(key), config);
    }

    private OpenAiClient client() {
        return client("openai", KEY);
    }

    @Test
    void generateSendsStrictSchemaAndReadsTopLevelOutputAndUsage() {
        body = """
                {"status":"completed","output_text":%s,
                 "usage":{"input_tokens":30,"output_tokens":20,"output_tokens_details":{"reasoning_tokens":10}}}
                """.formatted(JSON.valueToTree("{\"inScope\":true,\"answer\":\"Chăm sóc\"}"));
        OpenAiClient client = client();

        assertThat(client.llmModel()).isEqualTo("test-chat-model");
        assertThat(client.generate("Hệ thống", "Câu hỏi")).isEqualTo(new LlmAnswer(true, "Chăm sóc", 30, 20, 10));

        JsonNode schema = assertResponseRequest(2000);
        assertThat((Iterable<JsonNode>) schema.path("required")).containsExactlyInAnyOrder(JSON.valueToTree("inScope"), JSON.valueToTree("answer"));
        assertThat(schema.at("/properties/inScope/type").asText()).isEqualTo("boolean");
        assertThat(schema.at("/properties/answer/type").asText()).isEqualTo("string");
    }

    @Test
    void generateCategorizedReadsNestedTextAfterReasoningItem() {
        body = nestedAnswer("{\"category\":\"MEDICAL_RISK\",\"answer\":\"Gặp bác sĩ thú y\"}");

        LlmAnswer answer = client().generateCategorized("Hệ thống", "Câu hỏi");

        assertThat(answer).isEqualTo(new LlmAnswer(false, "Gặp bác sĩ thú y", null, null, null, AnswerCategory.MEDICAL_RISK));
        JsonNode categories = assertResponseRequest(2000).at("/properties/category/enum");
        assertThat((Iterable<JsonNode>) categories).containsExactly(JSON.valueToTree("PET_CARE"), JSON.valueToTree("MEDICAL_RISK"),
                JSON.valueToTree("OUT_OF_DOMAIN"), JSON.valueToTree("BUSINESS"), JSON.valueToTree("BLOCKED"));
    }

    @Test
    void classifyUsesLabelEnumAndClassificationTokenBudget() {
        body = nestedAnswer("{\"label\":\"VACCINATION_SCHEDULE\"}");

        assertThat(client().classify("Hệ thống", "Câu hỏi", LABELS)).isEqualTo("VACCINATION_SCHEDULE");

        JsonNode schema = assertResponseRequest(500);
        assertThat((Iterable<JsonNode>) schema.path("required")).containsExactly(JSON.valueToTree("label"));
        assertThat(schema.at("/properties/label/enum")).isEqualTo(JSON.valueToTree(LABELS));
    }

    @Test
    void classifyRejectsLabelOutsideEnum() {
        body = nestedAnswer("{\"label\":\"OTHER\"}");
        assertFailure(ChatErrorKind.PROVIDER_ERROR, () -> client().classify("Hệ thống", "Câu hỏi", LABELS));
    }

    @Test
    void embedQuerySendsOneInputAndReturns768Dimensions() {
        body = "{\"data\":[{\"index\":0,\"embedding\":" + vectorJson(768, "0.25") + "}]}";
        OpenAiClient client = client();

        assertThat(client.embeddingModel()).isEqualTo("test-embedding-model");
        assertThat(client.embedQuery("Câu hỏi")).hasSize(768).containsOnly(0.25f);
        assertEmbeddingRequest(List.of("Câu hỏi"));
    }

    @Test
    void embedDocumentsRestoresInputOrderFromIndexes() {
        body = """
                {"data":[{"index":1,"embedding":%s},{"index":0,"embedding":%s}]}
                """.formatted(vectorJson(768, "0.5"), vectorJson(768, "0.25"));

        List<float[]> vectors = client().embedDocuments(List.of("Đoạn một", "Đoạn hai"));

        assertThat(vectors).hasSize(2);
        assertThat(vectors.get(0)).hasSize(768).containsOnly(0.25f);
        assertThat(vectors.get(1)).hasSize(768).containsOnly(0.5f);
        assertEmbeddingRequest(List.of("Đoạn một", "Đoạn hai"));
    }

    @Test
    void emptyEmbeddingBatchDoesNotCallProvider() {
        assertThat(client().embedDocuments(List.of())).isEmpty();
        assertThat(requests).isEmpty();
    }

    @Test
    void rejectsWrongVectorLengthInBatch() {
        body = """
                {"data":[{"index":0,"embedding":%s},{"index":1,"embedding":[0.5]}]}
                """.formatted(vectorJson(768, "0.25"));
        assertFailure(ChatErrorKind.PROVIDER_ERROR, () -> client().embedDocuments(List.of("Một", "Hai")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"status\":\"incomplete\",\"output_text\":\"{\\\"inScope\\\":true,\\\"answer\\\":\\\"Có\\\"}\"}",
            "{\"status\":\"completed\",\"output\":[{\"content\":[{\"type\":\"refusal\",\"refusal\":\"Từ chối\"}]}]}",
            "{\"status\":\"completed\",\"output_text\":\"  \"}",
            "{\"status\":\"completed\",\"output_text\":\"not-json\"}"
    })
    void rejectsUnusableResponses(String responseBody) {
        body = responseBody;
        assertFailure(ChatErrorKind.PROVIDER_ERROR, () -> client().generate("Hệ thống", "Câu hỏi"));
    }

    @Test
    void rateLimitIsClassifiedWithoutLeakingResponseBody() {
        status = 429;
        body = "{\"error\":\"" + KEY + "\"}";
        assertThatThrownBy(() -> client().generate("Hệ thống", "Câu hỏi"))
                .isInstanceOfSatisfying(AiProviderException.class, e -> {
                    assertThat(e.kind()).isEqualTo(ChatErrorKind.PROVIDER_RATE_LIMIT);
                    assertThat(e).hasMessageNotContaining(KEY).hasNoCause();
                });
    }

    @Test
    void blankKeyAndOffFailBeforeHttpCallOrTimeoutLookup() {
        assertFailure(ChatErrorKind.NO_KEY, () -> client("openai", " ").generate("Hệ thống", "Câu hỏi"));
        assertFailure(ChatErrorKind.NO_KEY, () -> client("off", KEY).embedQuery("Câu hỏi"));
        assertThat(requests).isEmpty();
        verifyNoInteractions(config);
        assertThat(props(KEY).toString()).contains("<masked>").doesNotContain(KEY);
    }

    @Test
    void readsTimeoutForEveryHttpCall() {
        body = nestedAnswer("{\"label\":\"CARE\"}");
        OpenAiClient client = client();
        client.classify("Hệ thống", "Câu hỏi", LABELS);
        client.classify("Hệ thống", "Câu hỏi khác", LABELS);
        verify(config, times(2)).getInt(ConfigKey.AI_LLM_TIMEOUT_SECONDS);
    }

    @Test
    void providerSelectionRegistersExactlyOneClientForBothInterfaces() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(OpenAiClient.class, GeminiClient.class)
                .withBean(SystemConfigApi.class, () -> config);
        runner.withPropertyValues("app.ai.provider=openai").run(context -> {
            assertThat(context).hasSingleBean(LlmClient.class).hasSingleBean(EmbeddingClient.class)
                    .hasSingleBean(OpenAiClient.class).doesNotHaveBean(GeminiClient.class)
                    .hasSingleBean(AiProperties.class).hasSingleBean(OpenAiProperties.class);
        });
        runner.run(context -> assertThat(context).hasSingleBean(GeminiClient.class).doesNotHaveBean(OpenAiClient.class));
        for (String provider : List.of("gemini", "off", "unknown", "OPENAI")) {
            runner.withPropertyValues("app.ai.provider=" + provider).run(context ->
                    assertThat(context).hasSingleBean(LlmClient.class).hasSingleBean(EmbeddingClient.class)
                            .hasSingleBean(GeminiClient.class).doesNotHaveBean(OpenAiClient.class));
        }
    }

    private JsonNode assertResponseRequest(int maxTokens) {
        JsonNode request = assertRequest("/v1/responses");
        assertThat(request.path("model").asText()).isEqualTo("test-chat-model");
        assertThat(request.path("instructions").asText()).isEqualTo("Hệ thống");
        assertThat(request.path("input").asText()).isEqualTo("Câu hỏi");
        assertThat(request.path("max_output_tokens").asInt()).isEqualTo(maxTokens);
        assertThat(request.has("temperature")).isFalse();
        JsonNode format = request.at("/text/format");
        assertThat(format.path("type").asText()).isEqualTo("json_schema");
        assertThat(format.path("name").asText()).isNotBlank();
        assertThat(format.path("strict").asBoolean()).isTrue();
        JsonNode schema = format.path("schema");
        assertThat(schema.path("type").asText()).isEqualTo("object");
        assertThat(schema.path("additionalProperties")).isEqualTo(JSON.valueToTree(false));
        return schema;
    }

    private void assertEmbeddingRequest(List<String> input) {
        JsonNode request = assertRequest("/v1/embeddings");
        assertThat(request.path("model").asText()).isEqualTo("test-embedding-model");
        assertThat(request.path("input")).isEqualTo(JSON.valueToTree(input));
        assertThat(request.path("dimensions").asInt()).isEqualTo(768);
    }

    private JsonNode assertRequest(String path) {
        assertThat(requests).hasSize(1);
        Recorded request = requests.getFirst();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo(path);
        assertThat(request.authorization()).isEqualTo("Bearer " + KEY);
        assertThat(request.body().toString()).doesNotContain(KEY);
        return request.body();
    }

    private static void assertFailure(ChatErrorKind kind, Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(AiProviderException.class,
                e -> assertThat(e.kind()).isEqualTo(kind));
    }

    private static String vectorJson(int dims, String value) {
        return "[" + String.join(",", Collections.nCopies(dims, value)) + "]";
    }

    private static String nestedAnswer(String answer) {
        return """
                {"status":"completed","output":[{"type":"reasoning"},
                  {"type":"message","content":[{"type":"output_text","text":%s}]}]}
                """.formatted(JSON.valueToTree(answer));
    }
}
