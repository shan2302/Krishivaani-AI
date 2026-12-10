package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final EmbeddingService embeddingService;

    public DocumentService(EmbeddingService embeddingService){
        this.embeddingService = embeddingService;
    }

    /**
     * Saves the document to PostgreSQL and embeds it into PgVector.
     *
     * @return DocumentUploadResult containing the saved doc and embedding vector.
     */
    public DocumentUploadResult uploadDocument(String title, String content, String category, String source){

//        1. Persist to PostgreSQL
        AgriculturalDocument saved = embeddingService.saveDocument(title, content, category, source);
        log.info("Document saved to DB: id={}, title={}", saved.getId(), saved.getTitle());

//        2. Embed into PgVector (non-final if it fails)
        boolean embeddingOk = false;
        try{
            embeddingService.embedAndStore(saved);
            embeddingOk = true;
            log.info("Document embedded into PgVector: id={}", saved.getId());
        }catch (Exception e){
            log.error("PgVector embedding failed for doc id={}: {}", saved.getId(), e.getMessage(), e);
//            Document is still persisted; embedding can be retrived via /api/v1/ai/ingest
        }
        return new DocumentUploadResult(saved,embeddingOk);
    }

//    ----- Inner record for result --------------
    public record DocumentUploadResult(AgriculturalDocument document, boolean embeddingSuccess){}
}
