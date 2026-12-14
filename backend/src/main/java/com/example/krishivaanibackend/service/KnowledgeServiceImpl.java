package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
import com.example.krishivaanibackend.repository.AgriculturalDocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class KnowledgeServiceImpl implements KnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeServiceImpl.class);
    public static final int DEFAULT_TOP_K = 4;
    public static final double DEFAULT_SIMILARITY_THRESHOLD = 0.3;

    private final AgriculturalDocumentRepository documentRepository;
    private final DocumentIngestionPipeline ingestionPipeline;
    private final VectorStore vectorStore;

    public KnowledgeServiceImpl(
            AgriculturalDocumentRepository documentRepository,
            DocumentIngestionPipeline ingestionPipeline,
            VectorStore vectorStore
    ) {
        this.documentRepository = documentRepository;
        this.ingestionPipeline = ingestionPipeline;
        this.vectorStore = vectorStore;
    }

    @Override
    public IngestResult ingestFile(MultipartFile file, String title, String category, String source, String sourceUrl,
                                   String language, String crop) {
        if (file == null || file.isEmpty()) {
            throw new KnowledgeIngestionException("File must not be null or empty.");
        }

        List<Document> extracted = ingestionPipeline.extractDocuments(file);
        String combinedText = extracted.stream()
                .map(Document::getText)
                .filter(t -> t != null && !t.isBlank())
                .collect(Collectors.joining("\n\n"));

        String resolvedTitle = (title != null && !title.isBlank())
                ? title.trim()
                : (file.getOriginalFilename() != null ? file.getOriginalFilename() : "Untitled Document");

        AgriculturalDocument saved = documentRepository.save(
                new AgriculturalDocument(resolvedTitle, combinedText, category, source)
        );

        int chunksStored;
        try {
            chunksStored = ingestionPipeline.chunkAndStore(extracted, saved, sourceUrl,
                    new DocumentIngestionPipeline.ChunkTags(language, crop));
        } catch (RuntimeException ex) {
            // Don't leave a partial upload behind (batches stored before the failure, or a row
            // without vectors); a retry would duplicate it.
            try {
                vectorStore.delete(new FilterExpressionBuilder()
                        .eq("documentId", String.valueOf(saved.getId())).build());
            } catch (RuntimeException cleanupEx) {
                log.warn("Could not remove partial vectors for documentId={}: {}", saved.getId(), cleanupEx.toString());
            }
            documentRepository.delete(saved);
            throw ex;
        }
        return new IngestResult(saved, chunksStored);
    }

    @Override
    public IngestResult ingestText(String title, String content, String category, String source, String sourceUrl) {
        if (title == null || title.isBlank()) {
            throw new KnowledgeIngestionException("Document title must not be blank.");
        }
        if (content == null || content.isBlank()) {
            throw new KnowledgeIngestionException("Document content must not be blank.");
        }

        AgriculturalDocument saved = documentRepository.save(
                new AgriculturalDocument(title.trim(), content, category, source)
        );
        int chunksStored = ingestionPipeline.ingestPlainText(saved, sourceUrl);
        return new IngestResult(saved, chunksStored);
    }

    @Override
    public List<Document> retrieveRelevantDocuments(String query, int topK, double similarityThreshold,
                                                    MetadataFilter filter) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Search query must not be null or blank.");
        }

        int effectiveTopK = topK > 0 ? topK : DEFAULT_TOP_K;
        double effectiveThreshold = (similarityThreshold >= 0.0 && similarityThreshold <= 1.0)
                ? similarityThreshold
                : DEFAULT_SIMILARITY_THRESHOLD;

        SearchRequest.Builder request = SearchRequest.builder()
                .query(query.trim())
                .topK(effectiveTopK)
                .similarityThreshold(effectiveThreshold);
        MetadataFilter effectiveFilter = filter != null ? filter : MetadataFilter.none();
        var expression = effectiveFilter.toExpression();
        if (expression != null) {
            request.filterExpression(expression);
        }
        List<Document> results = vectorStore.similaritySearch(request.build());
        log.info("Knowledge retrieval: query='{}', topK={}, threshold={}, filter={}, hits={}",
                query, effectiveTopK, effectiveThreshold, effectiveFilter, results != null ? results.size() : 0);

        return results != null ? results : List.of();
    }

    @Override
    public List<SourceCitationDTO> retrieveCitations(String query, int topK, double similarityThreshold,
                                                     MetadataFilter filter) {
        return retrieveRelevantDocuments(query, topK, similarityThreshold, filter)
                .stream()
                .map(SourceCitationDTO::from)
                .toList();
    }
}