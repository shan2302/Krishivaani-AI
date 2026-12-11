package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.ChatHistory;
import com.example.krishivaanibackend.repository.ChatHistoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatHistoryServiceTest {

    @Mock
    private ChatHistoryRepository repository;

    @InjectMocks
    private ChatHistoryService service;

    @Test
    void saveEntry_defaultsBlankSessionAndLanguage() {
        when(repository.save(any(ChatHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        ChatHistory saved = service.saveEntry("farmer@kv.in", "  ", "How to sow wheat?", "Drill at 5 cm.", null);

        ArgumentCaptor<ChatHistory> captor = ArgumentCaptor.forClass(ChatHistory.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getSessionId()).isEqualTo("default");
        assertThat(captor.getValue().getLanguage()).isEqualTo("en");
        assertThat(saved.getUserEmail()).isEqualTo("farmer@kv.in");
    }

    @Test
    void loadForUser_and_loadForSession_delegateToRepository() {
        ChatHistory entry = new ChatHistory("farmer@kv.in", "sess-1", "Q", "A", "hi");
        when(repository.findByUserEmailOrderByCreatedAtAsc("farmer@kv.in")).thenReturn(List.of(entry));
        when(repository.findBySessionIdOrderByCreatedAtAsc("sess-1")).thenReturn(List.of(entry));

        assertThat(service.loadForUser("farmer@kv.in")).hasSize(1);
        assertThat(service.loadForSession("sess-1")).hasSize(1);
        verify(repository).findByUserEmailOrderByCreatedAtAsc("farmer@kv.in");
        verify(repository).findBySessionIdOrderByCreatedAtAsc("sess-1");
    }
}
