package com.example.krishivaanibackend.dto;

import org.springframework.ai.document.Document;

import java.util.Map;

public class SourceCitationDTO {

    private String title;
    private String source;
    private String category;
    private String language;
    private Integer page;
    private String chunkId;
    private String sourceUrl;
    private String excerpt;
    private Double score;

    public SourceCitationDTO() {}

    public static SourceCitationDTO from(Document doc) {
        Map<String, Object> meta = doc.getMetadata();
        SourceCitationDTO dto = new SourceCitationDTO();
        dto.title = metaString(meta, "title", "Agricultural Reference");
        dto.source = metaString(meta, "source", "KrishiVaani Knowledge Base");
        dto.category = metaString(meta, "category", "general");
        dto.language = metaString(meta, "language", null);
        dto.page = metaInteger(meta, "page");
        dto.chunkId = metaString(meta, "chunkId", doc.getId());
        dto.sourceUrl = metaString(meta, "sourceUrl", null);
        dto.score = doc.getScore();

        String text = doc.getText() != null ? doc.getText().trim() : "";
        dto.excerpt = text.length() > 220 ? text.substring(0, 217) + "..." : text;
        return dto;
    }

    private static String metaString(Map<String, Object> meta, String key, String fallback) {
        if (meta == null || !meta.containsKey(key) || meta.get(key) == null) {
            return fallback;
        }
        String val = String.valueOf(meta.get(key)).trim();
        return val.isEmpty() ? fallback : val;
    }

    private static Integer metaInteger(Map<String, Object> meta, String key) {
        if (meta == null || !meta.containsKey(key) || meta.get(key) == null) {
            return null;
        }
        Object val = meta.get(key);
        if (val instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(val).trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public Integer getPage() { return page; }
    public void setPage(Integer page) { this.page = page; }
    public String getChunkId() { return chunkId; }
    public void setChunkId(String chunkId) { this.chunkId = chunkId; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getExcerpt() { return excerpt; }
    public void setExcerpt(String excerpt) { this.excerpt = excerpt; }
    public Double getScore() { return score; }
    public void setScore(Double score) { this.score = score; }
}