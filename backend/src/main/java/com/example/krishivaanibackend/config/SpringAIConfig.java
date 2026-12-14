package com.example.krishivaanibackend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.TokenCountBatchingStrategy;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration
public class SpringAIConfig {

    private static final Logger log = LoggerFactory.getLogger(SpringAIConfig.class);
    private static final int MAX_EMBEDDING_BATCH_DOCS = 20;
    private static final int MAX_EMBEDDING_429_RETRIES = 6;
    private static final Pattern RETRY_IN_PATTERN =
            Pattern.compile("retry in\\s+([0-9]+(?:\\.[0-9]+)?)s", Pattern.CASE_INSENSITIVE);

    private static final String KRISHIVAANI_SYSTEM_PROMPT = """
            You are KrishiVaani AI, an expert and empathetic agricultural advisor for Indian farmers.
                    Provide practical, safe, step-by-step advice on crop management, fertilizers, pest control,
                    and irrigation. Always respond in the requested language (English, Hindi, or Kannada).
            """;

    @Bean
    public ChatClient chatClient(ChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultSystem(KRISHIVAANI_SYSTEM_PROMPT)
                .build();
    }

    /**
     * Gemini's OpenAI-compatible embeddings endpoint caps inputs per request;
     * sub-batch TokenCountBatchingStrategy output so large PDF/OCR uploads stay within limits.
     */
    @Bean
    public BatchingStrategy embeddingBatchingStrategy() {
        TokenCountBatchingStrategy tokenBatcher = new TokenCountBatchingStrategy();
        return documents -> {
            List<List<Document>> tokenBatches = tokenBatcher.batch(documents);
            List<List<Document>> capped = new ArrayList<>();
            for (List<Document> batch : tokenBatches) {
                for (int i = 0; i < batch.size(); i += MAX_EMBEDDING_BATCH_DOCS) {
                    capped.add(batch.subList(i, Math.min(i + MAX_EMBEDDING_BATCH_DOCS, batch.size())));
                }
            }
            return capped;
        };
    }

    /**
     * Wraps EmbeddingModel outside OkHttp so 429 free-tier TPM sleeps do not trigger OkHttp callTimeout.
     */
    @Bean
    public static BeanPostProcessor embeddingRateLimitRetryPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof EmbeddingModel delegate && !(bean instanceof RateLimitRetryingEmbeddingModel)) {
                    return new RateLimitRetryingEmbeddingModel(delegate);
                }
                return bean;
            }
        };
    }

    /**
     * Interceptor to fix missing 'index'/'model'/'usage' fields in Gemini's OpenAI-compatible embedding responses.
     */
    @Bean
    public org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer geminiEmbeddingIndexFixer() {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        return builder -> builder.interceptor(chain -> {
            okhttp3.Response response = chain.proceed(chain.request());
            if (response.isSuccessful() && response.body() != null) {
                okhttp3.MediaType mediaType = response.body().contentType();
                String contentTypeStr = mediaType != null ? mediaType.toString() : "";
                if (contentTypeStr.contains("application/json")) {
                    String bodyString = response.body().string();
                    if (bodyString.contains("\"embedding\"")) {
                        try {
                            com.fasterxml.jackson.databind.JsonNode root = mapper.readTree(bodyString);
                            if (root.isObject()) {
                                com.fasterxml.jackson.databind.node.ObjectNode rootObj =
                                        (com.fasterxml.jackson.databind.node.ObjectNode) root;

                                if (!rootObj.has("model")) {
                                    rootObj.put("model", "gemini-embedding-2-preview");
                                }
                                if (!rootObj.has("usage")) {
                                    com.fasterxml.jackson.databind.node.ObjectNode usage = rootObj.putObject("usage");
                                    usage.put("prompt_tokens", 0L);
                                    usage.put("total_tokens", 0L);
                                }
                                if (rootObj.has("data") && rootObj.get("data").isArray()) {
                                    com.fasterxml.jackson.databind.node.ArrayNode dataArray =
                                            (com.fasterxml.jackson.databind.node.ArrayNode) rootObj.get("data");
                                    for (int i = 0; i < dataArray.size(); i++) {
                                        com.fasterxml.jackson.databind.JsonNode item = dataArray.get(i);
                                        if (item.isObject() && !item.has("index")) {
                                            ((com.fasterxml.jackson.databind.node.ObjectNode) item).put("index", i);
                                        }
                                    }
                                }

                                String fixedBody = mapper.writeValueAsString(rootObj);
                                okhttp3.ResponseBody newBody = okhttp3.ResponseBody.create(fixedBody, mediaType);
                                return response.newBuilder().body(newBody).build();
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    okhttp3.ResponseBody newBody = okhttp3.ResponseBody.create(bodyString, mediaType);
                    return response.newBuilder().body(newBody).build();
                }
            }
            return response;
        });
    }

    static final class RateLimitRetryingEmbeddingModel implements EmbeddingModel {

        private final EmbeddingModel delegate;

        RateLimitRetryingEmbeddingModel(EmbeddingModel delegate) {
            this.delegate = delegate;
        }

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            return withRetry(() -> delegate.call(request));
        }

        @Override
        public float[] embed(Document document) {
            return withRetry(() -> delegate.embed(document));
        }

        @Override
        public float[] embed(String text) {
            return withRetry(() -> delegate.embed(text));
        }

        @Override
        public List<float[]> embed(List<String> texts) {
            return withRetry(() -> delegate.embed(texts));
        }

        @Override
        public List<float[]> embed(List<Document> documents, EmbeddingOptions options, BatchingStrategy batchingStrategy) {
            List<List<Document>> batches = batchingStrategy.batch(documents);
            List<float[]> all = new ArrayList<>(documents.size());
            for (int i = 0; i < batches.size(); i++) {
                List<Document> batch = batches.get(i);
                List<String> texts = batch.stream().map(this::getEmbeddingContent).toList();
                EmbeddingResponse resp = call(new EmbeddingRequest(texts, options));
                resp.getResults().forEach(r -> all.add(r.getOutput()));
                if ((i + 1) % 5 == 0 || i + 1 == batches.size()) {
                    log.info("Embedded batch {}/{} ({} / {} chunks)", i + 1, batches.size(), all.size(), documents.size());
                }
            }
            return all;
        }

        @Override
        public EmbeddingResponse embedForResponse(List<String> texts) {
            return withRetry(() -> delegate.embedForResponse(texts));
        }

        @Override
        public int dimensions() {
            return delegate.dimensions();
        }

        private static <T> T withRetry(java.util.function.Supplier<T> op) {
            int attempt = 0;
            while (true) {
                try {
                    return op.get();
                } catch (RuntimeException ex) {
                    if (!isRateLimit(ex) || attempt >= MAX_EMBEDDING_429_RETRIES) {
                        throw ex;
                    }
                    long waitMs = parseRetryDelayMs(ex.getMessage(), attempt);
                    log.info("Gemini embedding 429 rate-limit (retry {}/{}), sleeping {} ms",
                            attempt + 1, MAX_EMBEDDING_429_RETRIES, waitMs);
                    try {
                        Thread.sleep(waitMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw ex;
                    }
                    attempt++;
                }
            }
        }

        private static boolean isRateLimit(Throwable t) {
            while (t != null) {
                String msg = t.getMessage() != null ? t.getMessage() : "";
                if (isDailyQuotaExhausted(msg)) {
                    return false;
                }
                if (t.getClass().getSimpleName().contains("RateLimit")
                        || msg.contains("429")
                        || msg.contains("exceeded your current quota")) {
                    return true;
                }
                t = t.getCause();
            }
            return false;
        }

        private static boolean isDailyQuotaExhausted(String msg) {
            if (msg == null || msg.isBlank()) {
                return false;
            }
            String lower = msg.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("requests per day") || lower.contains("free_tier_requests")) {
                return true;
            }
            Matcher m = RETRY_IN_PATTERN.matcher(msg);
            return m.find() && Double.parseDouble(m.group(1)) > 300.0;
        }

        private static long parseRetryDelayMs(String body, int attempt) {
            if (body != null) {
                Matcher m = RETRY_IN_PATTERN.matcher(body);
                if (m.find()) {
                    double secs = Double.parseDouble(m.group(1));
                    return Math.min(90_000L, Math.max(5_000L, (long) Math.ceil((secs + 2.0) * 1000L)));
                }
            }
            return attempt == 0 ? 62_000L : Math.min(90_000L, 62_000L + 15_000L * attempt);
        }
    }
}
