package com.example.krishivaanibackend.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * KV-153 / KV-100 / KV-129 / KV-097: one question for the research harness
 * ({@code research/scripts/run_experiments.py}).
 *
 * <p>{@code mode} picks the experiment: A = LLM only, B = RAG over English chunks only,
 * C = multilingual RAG (question-language filter with cross-lingual fallback).
 * Leaving {@code topK} / {@code threshold} empty uses the production values from RagService.
 */
public class ResearchEvaluationRequestDTO {

    @NotBlank(message = "Question cannot be blank")
    @Size(max = 2000, message = "Question must not exceed 2000 characters")
    private String question;

    @Pattern(regexp = "^(en|hi|kn)$", message = "Language must be one of: en, hi, kn")
    private String language = "en";

    @NotBlank(message = "Mode is required")
    @Pattern(regexp = "^(A|B|C)$", message = "Mode must be one of: A, B, C")
    private String mode;

    @Min(value = 1, message = "topK must be at least 1")
    @Max(value = 20, message = "topK must not exceed 20")
    private Integer topK;

    @DecimalMin(value = "0.0", message = "threshold must be between 0 and 1")
    @DecimalMax(value = "1.0", message = "threshold must be between 0 and 1")
    private Double threshold;

    private String crop;
    private String category;

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public Integer getTopK() { return topK; }
    public void setTopK(Integer topK) { this.topK = topK; }
    public Double getThreshold() { return threshold; }
    public void setThreshold(Double threshold) { this.threshold = threshold; }
    public String getCrop() { return crop; }
    public void setCrop(String crop) { this.crop = crop; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
}
