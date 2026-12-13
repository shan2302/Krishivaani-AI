package com.example.krishivaanibackend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** KV-053 / KV-072: crop and category filters reach the vector store, and survive the language fallback. */
@ExtendWith(MockitoExtension.class)
class RagServiceMetadataFilterTest {

    @Mock private VectorStore vectorStore;
    @Mock private ChatClient chatClient;
    @Mock private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock private ChatClient.CallResponseSpec callResponseSpec;

    private RagService ragService;

    @BeforeEach
    void setUp() {
        ragService = new RagService(vectorStore, chatClient);
    }

    private void mockChatClientFlow(String llmOutput) {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(any(String.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn(llmOutput);
    }

    private static Document doc(String id, String text) {
        return Document.builder().id(id).text(text).metadata(Map.of("title", "T-" + id)).score(0.8).build();
    }

    @Test
    void answerWithCitations_cropAndCategory_areSentAsFilterConditions() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc("1", "Paddy blast control.")));
        mockChatClientFlow("* Spray tricyclazole.");

        ragService.answerWithCitations("How to control blast?", "en", "paddy", "pest-control");

        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        String filter = captor.getValue().getFilterExpression().toString();
        assertThat(filter).contains("language").contains("en")
                .contains("crop").contains("Rice")
                .contains("category").contains("pest-control");
    }

    @Test
    void retrieve_fallbackDropsLanguageButKeepsCropFilter() {
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of())
                .thenReturn(List.of(doc("2", "Maize fall armyworm: spray emamectin benzoate.")));

        List<Document> docs = ragService.retrieve("मक्का में फॉल आर्मीवर्म", MetadataFilter.of("hi", "maize", null), 4, 0.3, true);

        assertThat(docs).hasSize(1);
        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore, times(2)).similaritySearch(captor.capture());
        assertThat(captor.getAllValues().get(0).getFilterExpression().toString()).contains("language").contains("Maize");
        String fallback = captor.getAllValues().get(1).getFilterExpression().toString();
        assertThat(fallback).contains("Maize").doesNotContain("language");
    }

    @Test
    void retrieve_withoutFallback_returnsEmptyWhenFilteredSearchFindsNothing() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        List<Document> docs = ragService.retrieve("query", MetadataFilter.of("en", null, null), 5, 0.0, false);

        assertThat(docs).isEmpty();
        verify(vectorStore, times(1)).similaritySearch(any(SearchRequest.class));
    }

    @Test
    void retrieve_overFetchesThenDeduplicatesToTopK() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                doc("a", "Same text"), doc("b", "same   TEXT"), doc("c", "Other"), doc("d", "Third"), doc("e", "Fourth")));

        List<Document> docs = ragService.retrieve("q", MetadataFilter.none(), 3, 0.0, false);

        assertThat(docs).extracting(Document::getId).containsExactly("a", "c", "d");
        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        assertThat(captor.getValue().getTopK()).isEqualTo(9); // 3 x FETCH_MULTIPLIER
        assertThat(captor.getValue().getFilterExpression()).isNull();
    }
}
