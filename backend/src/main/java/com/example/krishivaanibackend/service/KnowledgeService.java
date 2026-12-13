package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import org.springframework.ai.document.Document;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface KnowledgeService {
    /** Ingest a file; language/crop tags are detected per chunk. */
    default IngestResult ingestFile(
            MultipartFile file, String title,
            String category, String source,
            String sourceUrl) {
        return ingestFile(file, title, category, source, sourceUrl, null, null);
    }

    /**
     * KV-072 / KV-094 / KV-095: ingest a file with optional explicit {@code language}
     * (en/hi/kn; null = detect per chunk) and {@code crop} (comma-separated; added to detected crops).
     */
    IngestResult ingestFile(
            MultipartFile file, String title,
            String category, String source,
            String sourceUrl, String language, String crop);

    IngestResult ingestText(
            String title, String content,
            String category, String source,
            String sourceUrl);

    default List<Document> retrieveRelevantDocuments(
            String query, int topK,
            double similarityThreshold) {
        return retrieveRelevantDocuments(query, topK, similarityThreshold, MetadataFilter.none());
    }

    /** KV-072: retrieval restricted by language / crop / category metadata (no fallback). */
    List<Document> retrieveRelevantDocuments(
            String query, int topK,
            double similarityThreshold, MetadataFilter filter);

    default List<SourceCitationDTO> retrieveCitations(
            String query, int topK,
            double similarityThreshold) {
        return retrieveCitations(query, topK, similarityThreshold, MetadataFilter.none());
    }

    List<SourceCitationDTO> retrieveCitations(
            String query, int topK,
            double similarityThreshold, MetadataFilter filter);

    record IngestResult(
            AgriculturalDocument document,
            int chunksStored) {}
}
