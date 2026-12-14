package com.example.krishivaanibackend.service;


import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.stereotype.Component;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Extracts, chunks, tags and stores knowledge documents in PgVector.
 *
 * <ul>
 *   <li><b>KV-047</b> PDFs are read page by page with PDFBox so every chunk keeps its 1-based
 *       {@code page}; other formats go through Tika, {@code .txt/.md} through TextReader.</li>
 *   <li><b>KV-048</b> Each page is split separately with {@link TokenTextSplitter}, and the last
 *       {@code chunk-overlap-chars} characters of the previous chunk of the same page are prepended
 *       to the next one (Spring AI's splitter has no overlap option). The splitter's own per-input
 *       cap is set high so it never folds the rest of a long text into one giant final chunk;
 *       {@code max-num-chunks} is instead enforced per upload and fails loudly when exceeded.</li>
 *   <li><b>KV-049 / KV-072</b> Every chunk carries {@code language} (explicit, or detected from its
 *       script) and, when known, {@code crop} (list of canonical crop names) alongside
 *       {@code category}, {@code source}, {@code title}, {@code page} and ids.</li>
 * </ul>
 */
@Component
public class DocumentIngestionPipeline {

    private static Logger log = LoggerFactory.getLogger(DocumentIngestionPipeline.class);

    /** Per-input cap handed to TokenTextSplitter (Spring AI's own default); the real limit is maxNumChunks. */
    private static final int SPLITTER_PER_INPUT_CAP = 10_000;

    private final VectorStore vectorStore;
    private final TokenTextSplitter textSplitter;
    private final int maxNumChunks;
    private final int chunkOverlapChars;

    /** Chunks per vectorStore.add call; keeps each embedding request under the provider's batch cap. */
    private int embedBatchSize = 50;
    /** How often a rate-limited (HTTP 429) batch is retried before the upload fails. */
    private int embedMaxRetries = 6;
    /** Wait before retrying a rate-limited batch; per-minute quotas reset within a minute. */
    private long embedRetryWaitMs = 65_000;

    /** Optional per-upload tags. {@code language == null} → detect per chunk; {@code crop == null} → detect per chunk. */
    public record ChunkTags(String language, String crop) {
        public static ChunkTags none() {
            return new ChunkTags(null, null);
        }
    }

    public DocumentIngestionPipeline(
            VectorStore vectorStore,
            int chunkSize,
            int minChunkSizeChars,
            int minChunkLengthToEmbed,
            int maxNumChunks
    ) {
        this(vectorStore, chunkSize, minChunkSizeChars, minChunkLengthToEmbed, maxNumChunks, 0);
    }

    @Autowired
    public DocumentIngestionPipeline(
            VectorStore vectorStore,
            @Value("${krishivaani.ingestion.chunk-size:500}") int chunkSize,
            @Value("${krishivaani.ingestion.min-chunk-size-chars:200}") int minChunkSizeChars,
            @Value("${krishivaani.ingestion.min-chunk-length-to-embed:20}") int minChunkLengthToEmbed,
            @Value("${krishivaani.ingestion.max-num-chunks:5000}") int maxNumChunks,
            @Value("${krishivaani.ingestion.chunk-overlap-chars:0}") int chunkOverlapChars
    ) {
        this.vectorStore = vectorStore;
        this.maxNumChunks = maxNumChunks;
        this.chunkOverlapChars = Math.max(0, chunkOverlapChars);

        this.textSplitter = TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMinChunkSizeChars(minChunkSizeChars)
                .withMinChunkLengthToEmbed(minChunkLengthToEmbed)
                .withMaxNumChunks(SPLITTER_PER_INPUT_CAP)
                .withKeepSeparator(true)
                .build();
    }

    @Autowired
    void configureEmbedding(
            @Value("${krishivaani.ingestion.embed-batch-size:50}") int embedBatchSize,
            @Value("${krishivaani.ingestion.embed-max-retries:6}") int embedMaxRetries,
            @Value("${krishivaani.ingestion.embed-retry-wait-ms:65000}") long embedRetryWaitMs) {
        this.embedBatchSize = Math.max(1, embedBatchSize);
        this.embedMaxRetries = Math.max(0, embedMaxRetries);
        this.embedRetryWaitMs = Math.max(0, embedRetryWaitMs);
    }

    /** Postgres text columns reject NUL (0x00), which some PDFs emit; drop it from extracted text. */
    static List<Document> stripNulChars(List<Document> docs) {
        List<Document> out = new ArrayList<>(docs.size());
        for (Document d : docs) {
            String text = d.getText();
            if (text != null && text.indexOf('\u0000') >= 0) {
                out.add(new Document(text.replace("\u0000", ""), new HashMap<>(d.getMetadata())));
            } else {
                out.add(d);
            }
        }
        return out;
    }

    public List<Document> extractDocuments(MultipartFile file){
        if(file == null ||  file.isEmpty()){
            throw new KnowledgeIngestionException("Uploaded file must not be null or empty.");
        }

        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "uploaded-document";
        String lower = filename.toLowerCase(Locale.ROOT);
        try {
            List<Document> rawDocs;
            if (lower.endsWith(".pdf")) {
                rawDocs = extractPdfPages(file.getBytes(), filename);
            } else {
                InputStreamResource resource = new InputStreamResource(file.getInputStream()){
                    @Override
                    public String getFilename(){
                        return filename;
                    }
                };
                if(lower.endsWith(".txt") || lower.endsWith(".md")){
                    TextReader textReader = new TextReader(resource);
                    textReader.setCharset(StandardCharsets.UTF_8);
                    rawDocs = splitPageMarkers(textReader.get());
                }else{
                    TikaDocumentReader tikaReader = new TikaDocumentReader(resource);
                    rawDocs = tikaReader.get();
                }
            }
            if(rawDocs == null || rawDocs.isEmpty() || rawDocs.stream().allMatch(d->d.getText()== null || d.getText().isBlank())){
                throw new KnowledgeIngestionException("No readable text could be extracted from file: " + filename);

            }
            return stripNulChars(rawDocs);
        }catch (IOException ex){
            throw new KnowledgeIngestionException("Failed to read uploaded file: " + filename, ex);
        }catch (KnowledgeIngestionException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new KnowledgeIngestionException("Document parsing failed for file: " + filename, ex);
        }

    }

    /**
     * Keeps only glyphs that fall inside the page's visible (crop) box.
     *
     * <p>Both ICAR PDFs are exported as two-page spreads: each page carries the text of the whole
     * spread, with the facing page's half positioned outside the page box (e.g. x = -397..0 on a
     * 432 pt wide page). A plain PDFTextStripper returns that hidden half too, so every passage was
     * extracted twice and attributed to two pages. Filtering by position gives exactly the text a
     * reader sees on that page.
     */
    static final class VisibleAreaTextStripper extends PDFTextStripper {
        VisibleAreaTextStripper() throws IOException {
            super();
        }

        @Override
        protected void processTextPosition(TextPosition text) {
            PDRectangle box = getCurrentPage().getCropBox();
            float x = text.getXDirAdj();
            float y = text.getYDirAdj();
            if (x >= -1f && x <= box.getWidth() + 1f && y >= -1f && y <= box.getHeight() + 1f) {
                super.processTextPosition(text);
            }
        }
    }

    /** One Document per non-blank PDF page, with metadata {@code page} (1-based). */
    private List<Document> extractPdfPages(byte[] bytes, String filename) throws IOException {
        List<Document> pages = new ArrayList<>();
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new VisibleAreaTextStripper();
            stripper.setSortByPosition(true);
            int pageCount = pdf.getNumberOfPages();
            for (int p = 1; p <= pageCount; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String text = stripper.getText(pdf);
                if (text == null || text.isBlank()) {
                    continue;
                }
                Map<String, Object> meta = new HashMap<>();
                meta.put("page", p);
                meta.put("source_file", filename);
                pages.add(new Document(text, meta));
            }
        }
        log.info("Extracted {} non-blank pages from PDF '{}'", pages.size(), filename);
        return pages;
    }

    /** A line consisting only of {@code [[page:N]]} starts the text of original page N. */
    private static final java.util.regex.Pattern PAGE_MARKER =
            java.util.regex.Pattern.compile("(?m)^\\[\\[page:(\\d+)]]\\s*$");

    /**
     * Text files produced from scanned or OCR'd PDFs (e.g. research/scripts/prepare_regional_sources.py)
     * mark each original page with a {@code [[page:N]]} line. Such a file is split into one
     * Document per page with metadata {@code page = N}, so citations keep the page of the source
     * PDF. Text without markers is returned unchanged.
     */
    static List<Document> splitPageMarkers(List<Document> docs) {
        List<Document> out = new ArrayList<>();
        for (Document doc : docs) {
            String text = doc.getText() != null ? doc.getText() : "";
            java.util.regex.Matcher m = PAGE_MARKER.matcher(text);
            List<int[]> marks = new ArrayList<>(); // {pageNo, markerStart, contentStart}
            while (m.find()) {
                marks.add(new int[]{Integer.parseInt(m.group(1)), m.start(), m.end()});
            }
            if (marks.isEmpty()) {
                out.add(doc);
                continue;
            }
            for (int i = 0; i < marks.size(); i++) {
                int end = i + 1 < marks.size() ? marks.get(i + 1)[1] : text.length();
                String pageText = text.substring(marks.get(i)[2], end).strip();
                if (pageText.isEmpty()) {
                    continue;
                }
                Map<String, Object> meta = new HashMap<>(doc.getMetadata());
                meta.put("page", marks.get(i)[0]);
                out.add(new Document(pageText, meta));
            }
        }
        return out;
    }

    public int chunkAndStore(List<Document> rawDocuments, AgriculturalDocument savedEntity, String sourceUrl){
        return chunkAndStore(rawDocuments, savedEntity, sourceUrl, ChunkTags.none());
    }

    public int chunkAndStore(List<Document> rawDocuments, AgriculturalDocument savedEntity, String sourceUrl,
                             ChunkTags tags){
        if (rawDocuments == null || rawDocuments.isEmpty()) {
            throw new KnowledgeIngestionException("Cannot ingest empty document list.");
        }
        List<Document> enrichedChunks = buildChunks(rawDocuments, savedEntity, sourceUrl,
                tags != null ? tags : ChunkTags.none());

        for (int from = 0; from < enrichedChunks.size(); from += embedBatchSize) {
            List<Document> batch = enrichedChunks.subList(from, Math.min(from + embedBatchSize, enrichedChunks.size()));
            addBatchWithRetry(batch, from, enrichedChunks.size(), savedEntity);
        }
        log.info("Stored {} chunks in PgVector for documentId={}, title='{}'",
                enrichedChunks.size(), savedEntity.getId(), savedEntity.getTitle());
        return enrichedChunks.size();
    }

    private void addBatchWithRetry(List<Document> batch, int offset, int total, AgriculturalDocument savedEntity) {
        for (int attempt = 0; ; attempt++) {
            try {
                vectorStore.add(batch);
                log.info("Embedded chunks {}-{} of {} for documentId={}",
                        offset + 1, offset + batch.size(), total, savedEntity.getId());
                return;
            } catch (Exception ex) {
                if (isRateLimited(ex) && attempt < embedMaxRetries) {
                    log.warn("Embedding rate-limited at chunk {} of {} (attempt {}/{}); waiting {} ms",
                            offset + 1, total, attempt + 1, embedMaxRetries, embedRetryWaitMs);
                    sleep(embedRetryWaitMs);
                    continue;
                }
                log.error("Failed to embed/store chunks {}-{} of {} for documentId={}: {}",
                        offset + 1, offset + batch.size(), total, savedEntity.getId(), rootMessage(ex));
                throw new KnowledgeIngestionException(
                        "Failed to embed or store chunks in PgVector for document: " + savedEntity.getTitle(), ex);
            }
        }
    }

    static boolean isRateLimited(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            String m = t.getMessage();
            if (m != null && (m.contains("429") || m.contains("RESOURCE_EXHAUSTED")
                    || m.toLowerCase(Locale.ROOT).contains("quota"))) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    private static String rootMessage(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        String m = t.getMessage();
        return t.getClass().getSimpleName() + (m == null ? "" : ": " + (m.length() > 1000 ? m.substring(0, 1000) : m));
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new KnowledgeIngestionException("Interrupted while waiting for embedding rate limit", ie);
        }
    }

    /** Splits, overlaps and tags chunks without storing them (package-visible for tests). */
    List<Document> buildChunks(List<Document> rawDocuments, AgriculturalDocument savedEntity, String sourceUrl,
                               ChunkTags tags) {
        String explicitLanguage = ChunkMetadataTagger.normalizeLanguage(tags.language());
        List<String> explicitCrops = ChunkMetadataTagger.normalizeCrops(tags.crop());
        String docIdStr = savedEntity.getId() != null ? String.valueOf(savedEntity.getId()) : "unsaved";

        List<Document> enrichedChunks = new ArrayList<>();
        int chunkCounter = 0;
        for (Document raw : rawDocuments) {
            if (raw.getText() == null || raw.getText().isBlank()) {
                continue;
            }
            List<Document> pieces = textSplitter.apply(List.of(raw));
            String previousText = null;
            for (Document piece : pieces) {
                if (chunkCounter >= maxNumChunks) {
                    throw new KnowledgeIngestionException(String.format(
                            "Document '%s' produced more than %d chunks (krishivaani.ingestion.max-num-chunks). "
                                    + "Raise the limit or split the document.", savedEntity.getTitle(), maxNumChunks));
                }
                String ownText = piece.getText();
                String text = withOverlap(previousText, ownText);
                previousText = ownText;

                Map<String, Object> metadata = new HashMap<>(piece.getMetadata());
                String chunkId = docIdStr + "-chunk-" + chunkCounter;

                metadata.put("documentId", docIdStr);
                metadata.put("title", savedEntity.getTitle());
                metadata.put("source", savedEntity.getSource() != null ? savedEntity.getSource() : "Unknown Source");
                metadata.put("category", savedEntity.getCategory() != null ? savedEntity.getCategory() : "general");
                metadata.put("chunkIndex", chunkCounter);
                metadata.put("chunkId", chunkId);
                if (sourceUrl != null && !sourceUrl.isBlank()) {
                    metadata.put("sourceUrl", sourceUrl.trim());
                }
                // Preserve page_number if provided by another reader, normalized under "page"
                if (!metadata.containsKey("page") && metadata.containsKey("page_number")) {
                    metadata.put("page", metadata.get("page_number"));
                }
                metadata.put("language", explicitLanguage != null
                        ? explicitLanguage : ChunkMetadataTagger.detectLanguage(ownText));
                LinkedHashSet<String> crops = new LinkedHashSet<>(explicitCrops);
                crops.addAll(ChunkMetadataTagger.detectCrops(ownText));
                if (!crops.isEmpty()) {
                    metadata.put("crop", new ArrayList<>(crops));
                }

                enrichedChunks.add(new Document(text, metadata));
                chunkCounter++;
            }
        }
        if (enrichedChunks.isEmpty()) {
            throw new KnowledgeIngestionException("Text splitting produced zero valid chunks.");
        }
        return enrichedChunks;
    }

    /** Prepends up to chunkOverlapChars of the previous chunk's tail, cut at a whitespace boundary. */
    private String withOverlap(String previousText, String text) {
        if (chunkOverlapChars == 0 || previousText == null || previousText.isBlank()) {
            return text;
        }
        String prev = previousText.strip();
        if (prev.length() <= chunkOverlapChars) {
            return prev + "\n" + text;
        }
        int start = prev.length() - chunkOverlapChars;
        int space = prev.indexOf(' ', start);
        String tail = (space >= 0 && space < prev.length() - 1) ? prev.substring(space + 1) : prev.substring(start);
        return tail + "\n" + text;
    }

    public int ingestPlainText(AgriculturalDocument savedEntity, String sourceUrl) {
        return ingestPlainText(savedEntity, sourceUrl, ChunkTags.none());
    }

    public int ingestPlainText(AgriculturalDocument savedEntity, String sourceUrl, ChunkTags tags) {
        if (savedEntity == null || savedEntity.getContent() == null || savedEntity.getContent().isBlank()) {
            throw new KnowledgeIngestionException("Document content must not be null or blank.");
        }
        Document raw = new Document(savedEntity.getContent(), Map.of("title", savedEntity.getTitle()));
        return chunkAndStore(List.of(raw), savedEntity, sourceUrl, tags);
    }
}
