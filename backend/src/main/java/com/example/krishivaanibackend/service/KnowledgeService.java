package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import org.springframework.ai.document.Document;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface KnowledgeService {
    IngestResult ingestFile(
            MultipartFile file, String title,
            String category, String source,
            String sourceUrl);

    IngestResult ingestText(
            String title, String content,
            String category, String source,
            String sourceUrl);

    List<Document> retrieveRelevantDocuments(
            String query, int topK,
            double similarityThreshold);

    List<SourceCitationDTO> retrieveCitations(
            String query, int topK,
            double similarityThreshold);

    record IngestResult(
            AgriculturalDocument document,
            int chunksStored) {}
}
