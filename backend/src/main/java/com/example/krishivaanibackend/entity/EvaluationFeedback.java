package com.example.krishivaanibackend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "evaluation_feedback", indexes = {
        @Index(name = "idx_eval_fb_lang", columnList = "language"),
        @Index(name = "idx_eval_fb_created", columnList = "created_at")
})
public class EvaluationFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_email", length = 150)
    private String userEmail;

    @Column(name = "question_id")
    private Long questionId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String query;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String answer;

    @Column(nullable = false, length = 10)
    private String language = "en";

    @Column(name = "experiment_mode", length = 32)
    private String experimentMode = "RAG";

    @Column(name = "accuracy_rating", nullable = false)
    private int accuracyRating;

    @Column(name = "relevance_rating", nullable = false)
    private int relevanceRating;

    @Column(name = "language_quality_rating", nullable = false)
    private int languageQualityRating;

    @Column(name = "hallucination_observed", nullable = false)
    private boolean hallucinationObserved;

    @Column(columnDefinition = "TEXT")
    private String comments;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public EvaluationFeedback() {}

    public Long getId() { return id; }
    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }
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
    public int getAccuracyRating() { return accuracyRating; }
    public void setAccuracyRating(int accuracyRating) { this.accuracyRating = accuracyRating; }
    public int getRelevanceRating() { return relevanceRating; }
    public void setRelevanceRating(int relevanceRating) { this.relevanceRating = relevanceRating; }
    public int getLanguageQualityRating() { return languageQualityRating; }
    public void setLanguageQualityRating(int languageQualityRating) { this.languageQualityRating = languageQualityRating; }
    public boolean isHallucinationObserved() { return hallucinationObserved; }
    public void setHallucinationObserved(boolean hallucinationObserved) { this.hallucinationObserved = hallucinationObserved; }
    public String getComments() { return comments; }
    public void setComments(String comments) { this.comments = comments; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
