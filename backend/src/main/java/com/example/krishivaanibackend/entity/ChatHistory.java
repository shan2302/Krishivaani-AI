package com.example.krishivaanibackend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "chat_history",indexes = {
        @Index(name = "idx_ch_user_email", columnList = "user_email"),
        @Index(name = "idx_ch_session_id", columnList = "session_id")
})
public class ChatHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(name = "user_email",length = 150)
    private String userEmail;

    @Column(name = "session_id",nullable = false,length = 64)
    private String sessionId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String query;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String answer;

    @Column(length = 10)
    private String language = "en";

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate(){
        createdAt = LocalDateTime.now();
    }

    public ChatHistory(){}

    public ChatHistory(String userEmail, String sessionId, String query, String answer,String language){
        this.userEmail = userEmail;
        this.sessionId = sessionId;
        this.query = query;
        this.answer = answer;
        this.language = language;
    }

    public long getId() {
        return id;
    }
    public String getUserEmail() { return userEmail; }
    public String getSessionId() { return sessionId; }
    public String getQuery() { return query; }
    public String getAnswer() { return answer; }
    public String getLanguage() { return language; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
