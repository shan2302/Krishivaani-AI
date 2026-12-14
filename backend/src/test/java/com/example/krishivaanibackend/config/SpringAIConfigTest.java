package com.example.krishivaanibackend.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SpringAIConfigTest {

    @Test
    void embeddingBatchingStrategy_capsLargeDocumentListAt20PerBatch() {
        SpringAIConfig config = new SpringAIConfig();
        BatchingStrategy strategy = config.embeddingBatchingStrategy();

        List<Document> docs = IntStream.range(0, 45)
                .mapToObj(i -> new Document("Chunk content #" + i + " rice kharif irrigation advisory"))
                .toList();

        List<List<Document>> batches = strategy.batch(docs);
        assertThat(batches).hasSize(3);
        assertThat(batches.get(0)).hasSize(20);
        assertThat(batches.get(1)).hasSize(20);
        assertThat(batches.get(2)).hasSize(5);
    }

    @Test
    void rateLimitRetryingEmbeddingModel_failsFastOnDailyQuotaExhaustion() {
        AtomicInteger calls = new AtomicInteger();
        EmbeddingModel delegate = new EmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                calls.incrementAndGet();
                throw new RuntimeException("429 Quota exceeded for metric: embed_content_free_tier_requests, retry in 48465s");
            }

            @Override
            public float[] embed(Document document) {
                return new float[]{0.1f};
            }
        };

        SpringAIConfig.RateLimitRetryingEmbeddingModel wrapped =
                new SpringAIConfig.RateLimitRetryingEmbeddingModel(delegate);

        assertThatThrownBy(() -> wrapped.call(new EmbeddingRequest(List.of("test"), null)))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("48465s");
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void isDailyQuotaExhausted_distinguishesPerMinuteVsDailyLimits() {
        assertThat(SpringAIConfig.RateLimitRetryingEmbeddingModel.isDailyQuotaExhausted(
                "429 embed_content_free_tier_requests, limit: 100, Embed content requests per minute limit exceeded. Please retry in 46.1s."))
                .isFalse();
        assertThat(SpringAIConfig.RateLimitRetryingEmbeddingModel.isDailyQuotaExhausted(
                "429 Quota exceeded for metric: embed_content_free_tier_requests, requests per day limit exceeded"))
                .isTrue();
    }

    @Test
    void rateLimitRetryingEmbeddingModel_succeedsWhenDelegateSucceeds() {
        EmbeddingModel delegate = new EmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                return new EmbeddingResponse(List.of(new Embedding(new float[]{0.5f, 0.25f}, 0)));
            }

            @Override
            public float[] embed(Document document) {
                return new float[]{0.5f, 0.25f};
            }
        };

        SpringAIConfig.RateLimitRetryingEmbeddingModel wrapped =
                new SpringAIConfig.RateLimitRetryingEmbeddingModel(delegate);

        EmbeddingResponse resp = wrapped.call(new EmbeddingRequest(List.of("rice"), null));
        assertThat(resp.getResults()).hasSize(1);
        assertThat(resp.getResults().get(0).getOutput()).containsExactly(0.5f, 0.25f);
    }
}
