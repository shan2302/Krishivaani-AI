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
import static org.mockito.Mockito.mock;

/** KV-048 / KV-049: per-page chunking, overlap, metadata tags and the per-upload chunk limit. */
@SuppressWarnings("unchecked")
class DocumentIngestionPipelineChunkingTest {

    private final AgriculturalDocument entity =
            new AgriculturalDocument("ICAR Kharif 2025", "n/a", "agro-advisory", "ICAR");

    /** ~12 sentences of ~10 tokens each: several chunks at chunkSize=40 tokens. */
    private static String longEnglishPage() {
        return IntStream.range(0, 12)
                .mapToObj(i -> "Sentence " + i + " says paddy needs balanced nitrogen and timely weeding.")
                .collect(Collectors.joining(" "));
    }

    private DocumentIngestionPipeline pipeline(int maxChunks, int overlap) {
        return new DocumentIngestionPipeline(mock(VectorStore.class), 40, 20, 5, maxChunks, overlap);
    }

    @Test
    void chunksCarryPageLanguageCropAndSequentialIds() {
        List<Document> pages = List.of(
                new Document(longEnglishPage(), Map.of("page", 7)),
                new Document("मक्का की बुवाई जून के अंतिम सप्ताह में करें और खरपतवार नियंत्रण करें।", Map.of("page", 8)));

        List<Document> chunks = pipeline(100, 0).buildChunks(pages, entity, null, DocumentIngestionPipeline.ChunkTags.none());

        assertThat(chunks.size()).isGreaterThan(2);
        Document first = chunks.get(0);
        assertThat(first.getMetadata()).containsEntry("page", 7).containsEntry("language", "en")
                .containsEntry("chunkId", "unsaved-chunk-0").containsEntry("category", "agro-advisory");
        assertThat((List<Object>) first.getMetadata().get("crop")).containsExactly("Rice");

        Document last = chunks.get(chunks.size() - 1);
        assertThat(last.getMetadata()).containsEntry("page", 8).containsEntry("language", "hi")
                .containsEntry("chunkIndex", chunks.size() - 1);
        // English vocabulary only: no crop tag for the Hindi chunk unless supplied explicitly
        assertThat(last.getMetadata()).doesNotContainKey("crop");
    }

    @Test
    void explicitLanguageAndCropOverrideDetection() {
        List<Document> pages = List.of(new Document("मक्का की बुवाई जून में करें।", Map.of("page", 3)));

        List<Document> chunks = pipeline(100, 0).buildChunks(pages, entity, null,
                new DocumentIngestionPipeline.ChunkTags("Marathi-is-not-supported", "maize"));
        assertThat(chunks.get(0).getMetadata()).containsEntry("language", "hi"); // unknown value → detection
        assertThat((List<Object>) chunks.get(0).getMetadata().get("crop")).containsExactly("Maize");

        chunks = pipeline(100, 0).buildChunks(pages, entity, null, new DocumentIngestionPipeline.ChunkTags("kn", null));
        assertThat(chunks.get(0).getMetadata()).containsEntry("language", "kn");
    }

    @Test
    void overlapPrependsTailOfPreviousChunkOnSamePageOnly() {
        List<Document> pages = List.of(
                new Document(longEnglishPage(), Map.of("page", 1)),
                new Document(longEnglishPage(), Map.of("page", 2)));

        List<Document> plain = pipeline(100, 0).buildChunks(pages, entity, null, DocumentIngestionPipeline.ChunkTags.none());
        List<Document> overlapped = pipeline(100, 30).buildChunks(pages, entity, null, DocumentIngestionPipeline.ChunkTags.none());

        assertThat(overlapped).hasSameSizeAs(plain);
        assertThat(overlapped.get(0).getText()).isEqualTo(plain.get(0).getText());
        // second chunk of page 1 starts with the tail of the first chunk
        String tailOfFirst = plain.get(0).getText().strip();
        String secondOverlapped = overlapped.get(1).getText();
        assertThat(secondOverlapped).endsWith(plain.get(1).getText());
        String prefix = secondOverlapped.substring(0, secondOverlapped.length() - plain.get(1).getText().length()).strip();
        assertThat(prefix).isNotEmpty().hasSizeLessThanOrEqualTo(30);
        assertThat(tailOfFirst).endsWith(prefix);

        // first chunk of page 2 gets no overlap from page 1
        int firstOfPage2 = IntStream.range(0, plain.size())
                .filter(i -> Integer.valueOf(2).equals(plain.get(i).getMetadata().get("page"))).findFirst().orElseThrow();
        assertThat(overlapped.get(firstOfPage2).getText()).isEqualTo(plain.get(firstOfPage2).getText());
    }

    @Test
    void longTextIsNeverFoldedIntoOneGiantChunk() {
        String veryLong = IntStream.range(0, 400).mapToObj(i -> "Line " + i + " about maize hybrids and spacing.")
                .collect(Collectors.joining(" "));
        List<Document> chunks = pipeline(10_000, 0).buildChunks(
                List.of(new Document(veryLong)), entity, null, DocumentIngestionPipeline.ChunkTags.none());

        int max = chunks.stream().mapToInt(c -> c.getText().length()).max().orElseThrow();
        assertThat(max).isLessThan(400); // 40-token chunks; the old behaviour put the remainder in one chunk
    }

    @Test
    void exceedingMaxNumChunksFailsInsteadOfTruncating() {
        List<Document> pages = List.of(new Document(longEnglishPage(), Map.of("page", 1)));
        KnowledgeIngestionException ex = assertThrows(KnowledgeIngestionException.class,
                () -> pipeline(2, 0).buildChunks(pages, entity, null, DocumentIngestionPipeline.ChunkTags.none()));
        assertThat(ex.getMessage()).contains("more than 2 chunks");
    }

    @Test
    void pageMarkersInTextFilesBecomePerPageDocuments() {
        String ocr = "[[page:85]]\nधान की नर्सरी जून में डालें।\n[[page:86]]\n\n[[page:87]]\nमक्का की बुवाई करें।\n";
        List<Document> pages = DocumentIngestionPipeline.splitPageMarkers(
                List.of(new Document(ocr, Map.of("source", "ocr"))));

        assertThat(pages).hasSize(2); // empty page 86 is skipped
        assertThat(pages.get(0).getMetadata()).containsEntry("page", 85).containsEntry("source", "ocr");
        assertThat(pages.get(0).getText()).isEqualTo("धान की नर्सरी जून में डालें।");
        assertThat(pages.get(1).getMetadata()).containsEntry("page", 87);

        Document plain = new Document("No markers here [[page:x]]");
        assertThat(DocumentIngestionPipeline.splitPageMarkers(List.of(plain))).containsExactly(plain);
    }
}
