package com.example.krishivaanibackend.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * KV-153 / KV-097: retrieval only (no LLM call), with the same over-fetch and de-duplication as the
 * chat path. {@code languageFilter} empty = search all languages; {@code crossLingualFallback}
 * repeats the search without the language condition when the filtered search finds nothing.
 */
public class ResearchRetrievalRequestDTO {

    @NotBlank(message = "Query cannot be blank")
    @Size(max = 2000, message = "Query must not exceed 2000 characters")
    private String query;

    @Pattern(regexp = "^(en|hi|kn)?$", message = "languageFilter must be one of: en, hi, kn (or empty)")
    private String languageFilter;

    @Min(value = 1, message = "topK must be at least 1")
    @Max(value = 20, message = "topK must not exceed 20")
    private Integer topK;

    @DecimalMin(value = "0.0", message = "threshold must be between 0 and 1")
    @DecimalMax(value = "1.0", message = "threshold must be between 0 and 1")
    private Double threshold;

    private boolean crossLingualFallback;
    private String crop;
    private String category;

    public String getQuery() { return query; }
    public void setQuery(String query) { this.query = query; }
    public String getLanguageFilter() { return languageFilter; }
    public void setLanguageFilter(String languageFilter) { this.languageFilter = languageFilter; }
    public Integer getTopK() { return topK; }
    public void setTopK(Integer topK) { this.topK = topK; }
    public Double getThreshold() { return threshold; }
    public void setThreshold(Double threshold) { this.threshold = threshold; }
    public boolean isCrossLingualFallback() { return crossLingualFallback; }
    public void setCrossLingualFallback(boolean crossLingualFallback) { this.crossLingualFallback = crossLingualFallback; }
    public String getCrop() { return crop; }
    public void setCrop(String crop) { this.crop = crop; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
}
