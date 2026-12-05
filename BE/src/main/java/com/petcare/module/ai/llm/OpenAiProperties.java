package com.petcare.module.ai.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cấu hình riêng của OpenAI. Khóa chỉ lấy từ biến môi trường. */
@ConfigurationProperties(prefix = "app.ai.openai")
public record OpenAiProperties(String apiKey, String baseUrl, String llmModel, String embeddingModel) {

    /** Không bao giờ in khóa: record tự sinh {@code toString} sẽ in mọi trường. */
    @Override
    public String toString() {
        return "OpenAiProperties[apiKey=" + (apiKey == null || apiKey.isBlank() ? "<unset>" : "<masked>")
                + ", baseUrl=" + baseUrl + ", llmModel=" + llmModel + ", embeddingModel=" + embeddingModel + "]";
    }
}
