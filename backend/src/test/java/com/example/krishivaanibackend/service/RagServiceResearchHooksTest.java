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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** KV-153: retrieveOrThrow surfaces failures; retrieve() (chat path) still degrades to an empty list. */
@ExtendWith(MockitoExtension.class)
class RagServiceResearchHooksTest {

    @Mock private VectorStore vectorStore;
    @Mock private ChatClient chatClient;
    @Mock private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock private ChatClient.CallResponseSpec callResponseSpec;

    private RagService ragService;

    @BeforeEach
    void setUp() {
        ragService = new RagService(vectorStore, chatClient);
    }

    @Test
    void retrieveOrThrow_propagatesVectorStoreFailure_whileRetrieveReturnsEmpty() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenThrow(new RuntimeException("db down"));

        assertThatThrownBy(() -> ragService.retrieveOrThrow("q", MetadataFilter.of("en", null, null), 4, 0.3, false))
                .hasMessageContaining("db down");
        assertThat(ragService.retrieve("q", MetadataFilter.of("en", null, null), 4, 0.3, true)).isEmpty();
    }

    @Test
    void retrieveOrThrow_overFetchesAndDeduplicates_likeRetrieve() {
        Document a = Document.builder().id("1").text("Same  text").metadata(Map.of("title", "T")).score(0.9).build();
        Document b = Document.builder().id("2").text("same text").metadata(Map.of("title", "T")).score(0.8).build();
        Document c = Document.builder().id("3").text("Other").metadata(Map.of("title", "T")).score(0.7).build();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(a, b, c));

        List<Document> docs = ragService.retrieveOrThrow("q", MetadataFilter.none(), 2, 0.3, false);

        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        assertThat(captor.getValue().getTopK()).isEqualTo(6);
        assertThat(docs).extracting(Document::getId).containsExactly("1", "3");
    }

    @Test
    void answerFromDocuments_usesGivenContext_andReturnsItsCitations() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(any(String.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("* Apply 120 kg N/ha.");
        Document d = Document.builder().id("9").text("Apply 120 kg N per ha in three splits.")
                .metadata(Map.of("title", "ICAR", "page", 24, "language", "en")).score(0.8).build();

        RagService.RagAnswerResult r = ragService.answerFromDocuments("How much N for paddy?", "en", List.of(d));

        verifyNoInteractions(vectorStore);
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(prompt.capture());
        assertThat(prompt.getValue()).contains("Apply 120 kg N per ha in three splits.");
        assertThat(r.answer()).isEqualTo("* Apply 120 kg N/ha.");
        assertThat(r.sources()).hasSize(1);
        assertThat(r.sources().get(0).getPage()).isEqualTo(24);
    }
}
