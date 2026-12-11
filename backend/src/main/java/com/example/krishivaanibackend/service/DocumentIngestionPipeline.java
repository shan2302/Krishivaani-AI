package com.example.krishivaanibackend.service;


import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.stereotype.Component;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Component
public class DocumentIngestionPipeline {

    private static Logger log = LoggerFactory.getLogger(DocumentIngestionPipeline.class);
    private final VectorStore vectorStore;
    private final TokenTextSplitter textSplitter;

    public DocumentIngestionPipeline(
            VectorStore vectorStore,
            @Value("${krishivaani.ingestion.chunk-size:500}") int chunkSize,
            @Value("${krishivaani.ingestion.min-chunk-size-chars:200}") int minChunkSizeChars,
            @Value("${krishivaani.ingestion.min-chunk-length-to-embed:20}") int minChunkLengthToEmbed,
            @Value("${krishivaani.ingestion.max-num-chunks:500}") int maxNumChunks
    ) {
        this.vectorStore = vectorStore;

        this.textSplitter = TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMinChunkSizeChars(minChunkSizeChars)
                .withMinChunkLengthToEmbed(minChunkLengthToEmbed)
                .withMaxNumChunks(maxNumChunks)
                .withKeepSeparator(true)
                .build();
    }

    public List<Document> extractDocuments(MultipartFile file){
        if(file == null ||  file.isEmpty()){
            throw new KnowledgeIngestionException("Uploaded file must not be null or empty.");
        }

        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "uploaded-document";
        try {
            InputStreamResource resource = new InputStreamResource(file.getInputStream()){
                @Override
                public String getFilename(){
                    return filename;

                }
            };

            List<Document> rawDocs;
            if(filename.toLowerCase().endsWith(".txt") || filename.toLowerCase().endsWith(".md")){
                TextReader textReader = new TextReader(resource);
                textReader.setCharset(StandardCharsets.UTF_8);
                rawDocs = textReader.get();
            }else{
                TikaDocumentReader tikaReader = new TikaDocumentReader(resource);
                rawDocs = tikaReader.get();
            }
            if(rawDocs == null || rawDocs.isEmpty() || rawDocs.stream().allMatch(d->d.getText()== null || d.getText().isBlank())){
                throw new KnowledgeIngestionException("No readable text could be extracted from file: " + filename);

            }
            return rawDocs;
        }catch (IOException ex){
            throw new KnowledgeIngestionException("Failed to read uploaded file: " + filename, ex);
        }catch (KnowledgeIngestionException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new KnowledgeIngestionException("Document parsing failed for file: " + filename, ex);
        }

    }

    public int chunkAndStore(List<Document> rawDocuments, AgriculturalDocument savedEntity, String sourceUrl){
        if (rawDocuments == null || rawDocuments.isEmpty()) {
            throw new KnowledgeIngestionException("Cannot ingest empty document list.");
        }

        List<Document> chunks = textSplitter.apply(rawDocuments);
        if (chunks.isEmpty()) {
            throw new KnowledgeIngestionException("Text splitting produced zero valid chunks.");
        }

        List<Document> enrichedChunks = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            Map<String, Object> metadata = new HashMap<>(chunk.getMetadata());

            String docIdStr = savedEntity.getId() != null ? String.valueOf(savedEntity.getId()) : "unsaved";
            String chunkId = docIdStr + "-chunk-" + i;

            metadata.put("documentId", docIdStr);
            metadata.put("title", savedEntity.getTitle());
            metadata.put("source", savedEntity.getSource() != null ? savedEntity.getSource() : "Unknown Source");
            metadata.put("category", savedEntity.getCategory() != null ? savedEntity.getCategory() : "general");
            metadata.put("chunkIndex", i);
            metadata.put("chunkId", chunkId);
            if (sourceUrl != null && !sourceUrl.isBlank()) {
                metadata.put("sourceUrl", sourceUrl.trim());
            }
            // Preserve page_number if provided by PDF/Tika reader, normalized under "page"
            if (!metadata.containsKey("page") && metadata.containsKey("page_number")) {
                metadata.put("page", metadata.get("page_number"));
            }

            enrichedChunks.add(new Document(chunk.getText(), metadata));
        }

        try {
            vectorStore.add(enrichedChunks);
            log.info("Stored {} chunks in PgVector for documentId={}, title='{}'",
                    enrichedChunks.size(), savedEntity.getId(), savedEntity.getTitle());
            return enrichedChunks.size();
        } catch (Exception ex) {
            throw new KnowledgeIngestionException(
                    "Failed to embed or store chunks in PgVector for document: " + savedEntity.getTitle(), ex);
        }
    }

    public int ingestPlainText(AgriculturalDocument savedEntity, String sourceUrl) {
        if (savedEntity == null || savedEntity.getContent() == null || savedEntity.getContent().isBlank()) {
            throw new KnowledgeIngestionException("Document content must not be null or blank.");
        }
        Document raw = new Document(savedEntity.getContent(), Map.of("title", savedEntity.getTitle()));
        return chunkAndStore(List.of(raw), savedEntity, sourceUrl);
    }
}
