package com.example.krishivaanibackend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "experiment_logs", indexes = {
        @Index(name = "idx_explog_type", columnList = "experiment_type"),
        @Index(name = "idx_explog_created_at", columnList = "created_at")
})
public class ExperimentLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "experiment_type", nullable = false, length = 40)
    private String experimentType; // A_LLM_ONLY, B_RAG, C_MULTILINGUAL_RAG

    @Column(nullable = false, columnDefinition = "TEXT")
    private String query;

    @Column(nullable = false, length = 10)
    private String language;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String response;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "retrieved_doc_count", nullable = false)
    private int retrievedDocCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public ExperimentLog() {}

    public ExperimentLog(
            String experimentType,
            String query,
            String language,
            String response,
            long latencyMs,
            int retrievedDocCount
    ) {
        this.experimentType = experimentType;
        this.query = query;
        this.language = language;
        this.response = response;
        this.latencyMs = latencyMs;
        this.retrievedDocCount = retrievedDocCount;
    }

    public Long getId() { return id; }
    public String getExperimentType() { return experimentType; }
    public String getQuery() { return query; }
    public String getLanguage() { return language; }
    public String getResponse() { return response; }
    public long getLatencyMs() { return latencyMs; }
    public int getRetrievedDocCount() { return retrievedDocCount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
