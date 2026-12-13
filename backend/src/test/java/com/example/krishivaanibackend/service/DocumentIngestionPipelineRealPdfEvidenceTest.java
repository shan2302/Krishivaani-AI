package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * KV-047 / KV-048 / KV-049 evidence check (Dheeraj, Phase 0).
 *
 * Runs the real {@link DocumentIngestionPipeline} (Tika extraction + TokenTextSplitter with the
 * production values from application.properties) on the two ICAR PDFs in
 * docs/agricultural_sources/raw. The VectorStore is mocked, so no embedding API key is needed;
 * the chunks that would have been embedded are captured and inspected instead.
 *
 * Opt-in because parsing a 17 MB PDF is slow: run with
 *   sh mvnw test -Dtest=DocumentIngestionPipelineRealPdfEvidenceTest -Dkv.evidence=true
 * Each run prints one "EVIDENCE|..." line per PDF.
 */
class DocumentIngestionPipelineRealPdfEvidenceTest {

    // Same values as krishivaani.ingestion.* in src/main/resources/application.properties
    private static final int CHUNK_SIZE = 500;
    private static final int MIN_CHUNK_SIZE_CHARS = 200;
    private static final int MIN_CHUNK_LENGTH_TO_EMBED = 20;
    private static final int MAX_NUM_CHUNKS = 5000;
    private static final int CHUNK_OVERLAP_CHARS = 200;

    @ParameterizedTest
    @ValueSource(strings = {
            "../docs/agricultural_sources/raw/ICAR/English/ICAR-En-Kharif-Agro-Advisories-for-Farmers-2025.pdf",
            "../docs/agricultural_sources/raw/ICAR/Regional_Languages/ICAR-Kharif-Agro-Advisories-for-Farmers-2025__multi-language (1).pdf",
            "../docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_HI.txt",
            "../docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_KN.txt"
    })
    @SuppressWarnings("unchecked")
    void extractsChunksAndTagsRealIcarPdf(String relativePath) throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("kv.evidence"), "set -Dkv.evidence=true to run");
        Path pdf = Path.of(relativePath);
        Assumptions.assumeTrue(Files.exists(pdf), "PDF not present: " + pdf);

        VectorStore vectorStore = mock(VectorStore.class);
        DocumentIngestionPipeline pipeline = new DocumentIngestionPipeline(
                vectorStore, CHUNK_SIZE, MIN_CHUNK_SIZE_CHARS, MIN_CHUNK_LENGTH_TO_EMBED, MAX_NUM_CHUNKS, CHUNK_OVERLAP_CHARS);

        MockMultipartFile file = new MockMultipartFile(
                "file", pdf.getFileName().toString(),
                pdf.toString().endsWith(".pdf") ? "application/pdf" : "text/plain", Files.readAllBytes(pdf));

        long t0 = System.nanoTime();
        List<Document> raw = pipeline.extractDocuments(file);
        long extractMs = (System.nanoTime() - t0) / 1_000_000;
        int extractedChars = raw.stream().mapToInt(d -> d.getText() == null ? 0 : d.getText().length()).sum();

        AgriculturalDocument entity = new AgriculturalDocument(
                "evidence-run", "n/a", "agro-advisory", "ICAR Kharif Agro-Advisories 2025");
        int stored = pipeline.chunkAndStore(raw, entity, "https://icar.gov.in/");

        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        List<Document> chunks = captor.getValue();

        Set<String> metadataKeys = new TreeSet<>(chunks.get(0).getMetadata().keySet());
        long withPage = chunks.stream().filter(c -> c.getMetadata().containsKey("page")).count();
        long withLanguage = chunks.stream().filter(c -> c.getMetadata().containsKey("language")).count();
        long withCrop = chunks.stream().filter(c -> c.getMetadata().containsKey("crop")).count();
        int lastChunkIdx = (int) chunks.get(chunks.size() - 1).getMetadata().get("chunkIndex");
        String lastChunkTail = tail(chunks.get(chunks.size() - 1).getText(), 80);
        String rawTail = tail(raw.get(raw.size() - 1).getText(), 80);
        int lastChunkChars = chunks.get(chunks.size() - 1).getText().length();
        int maxRegularChunkChars = chunks.subList(0, chunks.size() - 1).stream()
                .mapToInt(c -> c.getText().length()).max().orElse(0);

        java.util.Map<Object, Long> byLanguage = chunks.stream().collect(java.util.stream.Collectors.groupingBy(
                c -> c.getMetadata().getOrDefault("language", "none"), java.util.TreeMap::new, java.util.stream.Collectors.counting()));
        java.util.Map<String, Long> byCrop = chunks.stream()
                .flatMap(c -> ((List<String>) c.getMetadata().getOrDefault("crop", List.of())).stream())
                .collect(java.util.stream.Collectors.groupingBy(x -> x, java.util.TreeMap::new, java.util.stream.Collectors.counting()));
        int maxChunkChars = chunks.stream().mapToInt(c -> c.getText().length()).max().orElse(0);
        double meanChunkChars = chunks.stream().mapToInt(c -> c.getText().length()).average().orElse(0);
        int identicalNeighbourPages = 0;
        for (int i = 1; i < raw.size(); i++) {
            String a = raw.get(i - 1).getText().replaceAll("\\s+", " ").trim();
            String b = raw.get(i).getText().replaceAll("\\s+", " ").trim();
            if (!a.isEmpty() && a.equals(b)) identicalNeighbourPages++;
        }
        System.out.printf("EVIDENCE3|file=%s|pagesWithTextIdenticalToPreviousPage=%d%n", pdf.getFileName(), identicalNeighbourPages);
        System.out.printf("EVIDENCE2|file=%s|rawDocs(pages)=%d|chunks=%d|maxChunkChars=%d|meanChunkChars=%.0f|byLanguage=%s|byCrop=%s%n",
                pdf.getFileName(), raw.size(), chunks.size(), maxChunkChars, meanChunkChars, byLanguage, byCrop);
        System.out.printf(
                "EVIDENCE|file=%s|rawDocs=%d|extractedChars=%d|extractMs=%d|chunksStored=%d|maxNumChunks=%d"
                        + "|chunksWithPage=%d|chunksWithLanguage=%d|chunksWithCrop=%d|lastChunkIndex=%d"
                        + "|lastChunkChars=%d|maxOtherChunkChars=%d|metadataKeys=%s|lastChunkTail=%s|extractedTextTail=%s%n",
                pdf.getFileName(), raw.size(), extractedChars, extractMs, stored, MAX_NUM_CHUNKS,
                withPage, withLanguage, withCrop, lastChunkIdx, lastChunkChars, maxRegularChunkChars, metadataKeys, lastChunkTail, rawTail);

        assertThat(extractedChars).isGreaterThan(0);
        assertThat(stored).isEqualTo(chunks.size()).isPositive();
        assertThat(metadataKeys).contains("documentId", "title", "source", "category", "chunkId", "chunkIndex", "sourceUrl");
    }

    private static String tail(String s, int n) {
        if (s == null) return "";
        String flat = s.replaceAll("\\s+", " ").trim();
        return flat.length() <= n ? flat : flat.substring(flat.length() - n);
    }
}
