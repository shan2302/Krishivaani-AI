package com.example.krishivaanibackend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class EvaluationFeedbackRequestDTO {

    private Long questionId;

    @NotBlank(message = "Query text is required")
    @Size(max = 2000, message = "Query must not exceed 2000 characters")
    private String query;

    @NotBlank(message = "Answer text is required")
    @Size(max = 10000, message = "Answer must not exceed 10000 characters")
    private String answer;

    @Pattern(regexp = "^(en|hi|kn)$", message = "Language must be one of: en, hi, kn")
    private String language = "en";

    @Pattern(regexp = "^(RAG|LLM_ONLY|VOICE_RAG)$", message = "Experiment mode must be RAG, LLM_ONLY, or VOICE_RAG")
    private String experimentMode = "RAG";

    @NotNull(message = "Accuracy rating is required")
    @Min(value = 1, message = "Accuracy rating must be between 1 and 5")
    @Max(value = 5, message = "Accuracy rating must be between 1 and 5")
    private Integer accuracyRating;

    @NotNull(message = "Relevance rating is required")
    @Min(value = 1, message = "Relevance rating must be between 1 and 5")
    @Max(value = 5, message = "Relevance rating must be between 1 and 5")
    private Integer relevanceRating;

    @NotNull(message = "Language quality rating is required")
    @Min(value = 1, message = "Language quality rating must be between 1 and 5")
    @Max(value = 5, message = "Language quality rating must be between 1 and 5")
    private Integer languageQualityRating;

    private boolean hallucinationObserved;

    @Size(max = 1000, message = "Comments must not exceed 1000 characters")
    private String comments;

    public Long getQuestionId() { return questionId; }
    public void setQuestionId(Long questionId) { this.questionId = questionId; }
    public String getQuery() { return query; }
    public void setQuery(String query) { this.query = query; }
    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getExperimentMode() { return experimentMode; }
    public void setExperimentMode(String experimentMode) { this.experimentMode = experimentMode; }
    public Integer getAccuracyRating() { return accuracyRating; }
    public void setAccuracyRating(Integer accuracyRating) { this.accuracyRating = accuracyRating; }
    public Integer getRelevanceRating() { return relevanceRating; }
    public void setRelevanceRating(Integer relevanceRating) { this.relevanceRating = relevanceRating; }
    public Integer getLanguageQualityRating() { return languageQualityRating; }
    public void setLanguageQualityRating(Integer languageQualityRating) { this.languageQualityRating = languageQualityRating; }
    public boolean isHallucinationObserved() { return hallucinationObserved; }
    public void setHallucinationObserved(boolean hallucinationObserved) { this.hallucinationObserved = hallucinationObserved; }
    public String getComments() { return comments; }
    public void setComments(String comments) { this.comments = comments; }
}
