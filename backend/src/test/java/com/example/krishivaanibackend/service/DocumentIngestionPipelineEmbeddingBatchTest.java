package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class DocumentIngestionPipelineEmbeddingBatchTest {

    private static List<Document> pages(int n) {
        return IntStream.rangeClosed(1, n)
                .mapToObj(i -> new Document("Page " + i + " text about paddy blast management and nitrogen dose.",
                        Map.of("page", i)))
                .collect(Collectors.toList());
    }

    private static AgriculturalDocument entity() {
        return new AgriculturalDocument("Doc", "content", "Crops", "Test");
    }

    @Test
    void storesChunksInBatchesNoLargerThanConfigured() {
        VectorStore store = mock(VectorStore.class);
        DocumentIngestionPipeline p = new DocumentIngestionPipeline(store, 40, 20, 5, 5000, 0);
        p.configureEmbedding(3, 0, 0);

        int stored = p.chunkAndStore(pages(7), entity(), null);

        assertThat(stored).isEqualTo(7);
        verify(store, times(3)).add(anyList());
        verify(store, never()).add(argThat(l -> l.size() > 3));
    }

    @Test
    void retriesRateLimitedBatchThenSucceeds() {
        VectorStore store = mock(VectorStore.class);
        doThrow(new RuntimeException("HTTP 429 - RESOURCE_EXHAUSTED"))
                .doNothing()
                .when(store).add(anyList());
        DocumentIngestionPipeline p = new DocumentIngestionPipeline(store, 40, 20, 5, 5000, 0);
        p.configureEmbedding(50, 2, 0);

        assertThat(p.chunkAndStore(pages(2), entity(), null)).isEqualTo(2);
        verify(store, times(2)).add(anyList());
    }

    @Test
    void doesNotRetryNonRateLimitErrors() {
        VectorStore store = mock(VectorStore.class);
        doThrow(new RuntimeException("400 invalid argument")).when(store).add(anyList());
        DocumentIngestionPipeline p = new DocumentIngestionPipeline(store, 40, 20, 5, 5000, 0);
        p.configureEmbedding(50, 5, 0);

        assertThrows(KnowledgeIngestionException.class, () -> p.chunkAndStore(pages(2), entity(), null));
        verify(store, times(1)).add(anyList());
    }

    @Test
    void stripsNulCharactersFromExtractedText() {
        List<Document> out = DocumentIngestionPipeline.stripNulChars(
                List.of(new Document("ab\u0000c", Map.of("page", 1)), new Document("clean", Map.of())));
        assertThat(out.get(0).getText()).isEqualTo("abc");
        assertThat(out.get(0).getMetadata()).containsEntry("page", 1);
        assertThat(out.get(1).getText()).isEqualTo("clean");
    }
}
