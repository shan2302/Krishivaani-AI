package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.ChatHistory;
import com.example.krishivaanibackend.repository.ChatHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ChatHistoryService {

    private final ChatHistoryRepository repository;

    public ChatHistoryService(ChatHistoryRepository repository) {
        this.repository = repository;
    }

    public ChatHistory saveEntry(String userEmail, String sessionId, String query, String answer, String language) {
        String resolvedSession = (sessionId != null && !sessionId.isBlank()) ? sessionId.trim() : "default";
        String resolvedLang = (language != null && !language.isBlank()) ? language.trim().toLowerCase() : "en";
        return repository.save(new ChatHistory(userEmail, resolvedSession, query, answer, resolvedLang));
    }

    @Transactional(readOnly = true)
    public List<ChatHistory> loadForUser(String userEmail) {
        return repository.findByUserEmailOrderByCreatedAtAsc(userEmail);
    }

    @Transactional(readOnly = true)
    public List<ChatHistory> loadForSession(String sessionId) {
        return repository.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }
}
