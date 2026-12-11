package com.example.krishivaanibackend.repository;

import com.example.krishivaanibackend.entity.ChatHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatHistoryRepository extends JpaRepository<ChatHistory, Long> {
    List<ChatHistory> findByUserEmailOrderByCreatedAtAsc(String userEmail);
    List<ChatHistory> findBySessionIdOrderByCreatedAtAsc(String sessionId);
}
