package com.petcare.module.ai.llm;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.module.ai.entity.ChatErrorKind;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;

/**
 * OpenAI qua {@link RestClient}. Khóa chỉ đi trong header Authorization (BR-AI-25). Hết giờ theo [CFG]
 * {@code ai.llm.timeout_seconds}, đọc ở mỗi lần gọi. Client chỉ phân loại lỗi, không thử lại (BR-AI-10).
 */
@Component
@ConditionalOnExpression("'${app.ai.provider:gemini}' == 'openai'")
@EnableConfigurationProperties({AiProperties.class, OpenAiProperties.class})
public class OpenAiClient implements LlmClient, EmbeddingClient {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Map<String, Object> ANSWER_FIELDS = Map.of(
            "inScope", Map.of("type", "boolean"), "answer", Map.of("type", "string"));
    private static final Map<String, Object> CATEGORY_FIELDS = Map.of(
            "category", Map.of("type", "string", "enum", Arrays.stream(AnswerCategory.values()).map(Enum::name).toList()),
            "answer", Map.of("type", "string"));

    private final AiProperties ai;
    private final OpenAiProperties props;
    private final SystemConfigApi config;
    private final HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();

    public OpenAiClient(AiProperties ai, OpenAiProperties props, SystemConfigApi config) {
        this.ai = ai;
        this.props = props;
        this.config = config;
    }

    @Override
    public String llmModel() {
        return props.llmModel();
    }

    @Override
    public String embeddingModel() {
        return props.embeddingModel();
    }

    @Override
    public float[] embedQuery(String text) {
        return embedDocuments(List.of(text)).getFirst();
    }

    @Override
    public List<float[]> embedDocuments(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        JsonNode data = post("/embeddings", Map.of(
                "model", embeddingModel(), "input", texts, "dimensions", ai.embeddingDim())).path("data");
        if (!data.isArray() || data.size() != texts.size()) {
            throw providerError("Nhà cung cấp trả " + data.size() + " vector cho " + texts.size() + " đoạn");
        }
        // Đặt vector theo index để giữ thứ tự đầu vào và phát hiện index trùng hoặc thiếu.
        float[][] vectors = new float[texts.size()][];
        for (JsonNode item : data) {
            JsonNode indexNode = item.path("index");
            int index = indexNode.asInt(-1);
            if (!indexNode.isIntegralNumber() || !indexNode.canConvertToInt()
                    || index < 0 || index >= vectors.length || vectors[index] != null) {
                throw providerError("Chỉ số vector không hợp lệ");
            }
            vectors[index] = vector(item.path("embedding"));
        }
        return List.of(vectors);
    }

    @Override
    public LlmAnswer generate(String systemPrompt, String userBlock) {
        JsonNode response = generateContent(systemPrompt, userBlock, "scope_answer", ANSWER_FIELDS, 2000);
        JsonNode parsed = parsedAnswer(response);
        if (!parsed.path("inScope").isBoolean() || !parsed.path("answer").isTextual()) {
            throw providerError("JSON thiếu inScope / answer");
        }
        return answer(response, parsed.get("inScope").asBoolean(), parsed.get("answer").asText(), null);
    }

    @Override
    public LlmAnswer generateCategorized(String systemPrompt, String userBlock) {
        JsonNode response = generateContent(systemPrompt, userBlock, "categorized_answer", CATEGORY_FIELDS, 2000);
        JsonNode parsed = parsedAnswer(response);
        if (!parsed.path("category").isTextual() || !parsed.path("answer").isTextual()) {
            throw providerError("JSON thiếu category / answer");
        }
        AnswerCategory category = AnswerCategory.parse(parsed.get("category").asText());
        return answer(response, category == AnswerCategory.PET_CARE || category == AnswerCategory.OUT_OF_DOMAIN,
                parsed.get("answer").asText(), category);
    }

    @Override
    public String classify(String systemPrompt, String userBlock, List<String> labels) {
        JsonNode response = generateContent(systemPrompt, userBlock, "classification",
                Map.of("label", Map.of("type", "string", "enum", labels)), 500);
        JsonNode label = parsedAnswer(response).path("label");
        if (!label.isTextual() || !labels.contains(label.asText())) {
            throw providerError("Nhãn phân loại thiếu hoặc lạ");
        }
        return label.asText();
    }

    private JsonNode generateContent(String systemPrompt, String userBlock, String name, Map<String, Object> fields,
            int maxOutputTokens) {
        Map<String, Object> schema = Map.of("type", "object", "properties", fields,
                "required", List.copyOf(fields.keySet()), "additionalProperties", false);
        return post("/responses", Map.of(
                "model", llmModel(), "instructions", systemPrompt, "input", userBlock,
                "max_output_tokens", maxOutputTokens,
                "text", Map.of("format", Map.of("type", "json_schema", "name", name, "strict", true, "schema", schema))));
    }

    private static JsonNode parsedAnswer(JsonNode response) {
        if (!"completed".equals(response.path("status").asText())) {
            throw providerError("Nhà cung cấp chưa hoàn tất câu trả lời");
        }
        String outputText = response.path("output_text").textValue();
        StringBuilder nestedText = new StringBuilder();
        for (JsonNode item : response.path("output")) {
            for (JsonNode content : item.path("content")) {
                switch (content.path("type").asText()) {
                    case "refusal" -> throw providerError("Nhà cung cấp từ chối trả lời");
                    case "output_text" -> nestedText.append(content.path("text").asText(""));
                    default -> { }
                }
            }
        }
        String text = outputText == null ? nestedText.toString() : outputText;
        if (text.isBlank()) {
            throw providerError("Nhà cung cấp trả câu trả lời rỗng");
        }
        try {
            return JSON.readTree(text);
        } catch (JsonProcessingException e) {
            throw providerError("Câu trả lời không phải JSON");
        }
    }

    private static LlmAnswer answer(JsonNode response, boolean inScope, String text, AnswerCategory category) {
        JsonNode usage = response.path("usage");
        return new LlmAnswer(inScope, text, token(usage.path("input_tokens")), token(usage.path("output_tokens")),
                token(usage.at("/output_tokens_details/reasoning_tokens")), category);
    }

    private static Integer token(JsonNode value) {
        return value.isNumber() ? value.asInt() : null;
    }

    private float[] vector(JsonNode values) {
        if (!values.isArray() || values.size() != ai.embeddingDim()) {
            throw providerError("Số chiều vector " + values.size() + ", cần " + ai.embeddingDim());
        }
        float[] vector = new float[values.size()];
        for (int i = 0; i < vector.length; i++) {
            if (!values.get(i).isNumber()) {
                throw providerError("Vector chứa giá trị không phải số");
            }
            vector[i] = values.get(i).floatValue();
        }
        return vector;
    }

    private JsonNode post(String path, Object body) {
        if ("off".equalsIgnoreCase(ai.provider()) || props.apiKey() == null || props.apiKey().isBlank()) {
            throw new AiProviderException(ChatErrorKind.NO_KEY, "Chưa cấu hình khóa API của nhà cung cấp AI (OPENAI_API_KEY)");
        }
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(config.getInt(ConfigKey.AI_LLM_TIMEOUT_SECONDS)));
        try {
            JsonNode response = RestClient.builder().requestFactory(requestFactory).build().post()
                    .uri(URI.create(props.baseUrl() + path)).headers(headers -> headers.setBearerAuth(props.apiKey()))
                    .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
            if (response == null) {
                throw providerError("Nhà cung cấp trả thân rỗng");
            }
            return response;
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            ChatErrorKind kind = switch (status) {
                case 429 -> ChatErrorKind.PROVIDER_RATE_LIMIT;
                case 401, 403 -> ChatErrorKind.NO_KEY;
                default -> ChatErrorKind.PROVIDER_ERROR;
            };
            // Không giữ nội dung lỗi do nhà cung cấp trả về, vì có thể chứa khóa.
            throw new AiProviderException(kind, "Nhà cung cấp AI trả HTTP " + status);
        } catch (ResourceAccessException e) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
                    throw new AiProviderException(ChatErrorKind.TIMEOUT, "Nhà cung cấp AI quá hạn");
                }
            }
            throw providerError("Không kết nối được nhà cung cấp AI");
        } catch (RestClientException e) {
            throw providerError("Không đọc được phản hồi của nhà cung cấp AI");
        }
    }

    private static AiProviderException providerError(String message) {
        return new AiProviderException(ChatErrorKind.PROVIDER_ERROR, message);
    }
}
