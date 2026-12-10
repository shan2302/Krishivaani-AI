package com.example.krishivaanibackend.dto;

import com.example.krishivaanibackend.entity.AgriculturalDocument;

import java.time.LocalDateTime;

public class DocumentResponseDTO {

    private Long id;
    private String title;
    private String category;
    private String source;
    private int contentLength;  // character count - avoids echoing large content in the response
    private LocalDateTime createdAt;
    private boolean embeddingStored;   // true if PgVector upsert succeeded for this document

//  -- Factory Method ------------------------------------------------------

    public static DocumentResponseDTO from(AgriculturalDocument doc, boolean embeddingStored){
        DocumentResponseDTO dto = new DocumentResponseDTO();
        dto.id = doc.getId();
        dto.title = doc.getTitle();
        dto.category = doc.getCategory();
        dto.source = doc.getSource();
        dto.contentLength =  doc.getContent() != null ? doc.getContent().length() : 0;
        dto.createdAt = doc.getCreatedAt();
        dto.embeddingStored = embeddingStored;
        return dto;
    }

//    ---------- Getters -------------------------------------------------------------

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public String getSource() { return source; }
    public int getContentLength() { return contentLength; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public boolean isEmbeddingStored() { return embeddingStored; }
}
