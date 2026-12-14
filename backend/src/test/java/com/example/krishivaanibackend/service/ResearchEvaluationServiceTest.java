package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.ResearchEvaluationResponseDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** KV-153 / KV-097: Experiment B retrieves English chunks only; C keeps the production fallback. */
@ExtendWith(MockitoExtension.class)
class ResearchEvaluationServiceTest {

    @Mock private RagService ragService;
    @Mock private ChatClient chatClient;
    @Mock private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock private ChatClient.CallResponseSpec callResponseSpec;

    private ResearchEvaluationService service;

    @BeforeEach
    void setUp() {
        service = new ResearchEvaluationService(ragService, chatClient, new LanguageDetectionService());
    }

    private static Document doc(String id, String lang, int page) {
        return Document.builder().id(id).text("chunk " + id)
                .metadata(Map.of("title", "T", "language", lang, "page", page)).score(0.7).build();
    }

    @Test
    void modeB_hindiQuestion_filtersEnglishOnly_withoutFallback() {
        when(ragService.retrieveOrThrow(anyString(), any(MetadataFilter.class), anyInt(), anyDouble(), anyBoolean()))
                .thenReturn(List.of());
        when(ragService.answerFromDocuments(anyString(), anyString(), any()))
                .thenReturn(new RagService.RagAnswerResult("उत्तर", List.of()));

        ResearchEvaluationResponseDTO r = service.evaluate("B", "धान में कितना यूरिया डालें?", "hi",
                null, null, null, null);

        ArgumentCaptor<MetadataFilter> filter = ArgumentCaptor.forClass(MetadataFilter.class);
        verify(ragService, times(1)).retrieveOrThrow(anyString(), filter.capture(),
                eq(RagService.PRODUCTION_TOP_K), eq(RagService.PRODUCTION_SIMILARITY_THRESHOLD), eq(false));
        assertThat(filter.getValue().normalizedLanguage()).isEqualTo("en");
        assertThat(r.retrievalLanguageFilter()).isEqualTo("en");
        assertThat(r.crossLingualFallbackUsed()).isFalse();
        // The answer is still requested in the question's language.
        assertThat(r.questionLanguage()).isEqualTo("hi");
        verify(ragService).answerFromDocuments(anyString(), eq("hi"), eq(List.of()));
    }

    @Test
    void modeC_emptyFilteredSearch_fallsBackToAllLanguages() {
        Document en = doc("e1", "en", 24);
        when(ragService.retrieveOrThrow(anyString(), any(MetadataFilter.class), anyInt(), anyDouble(), anyBoolean()))
                .thenReturn(List.of(), List.of(en));
        when(ragService.answerFromDocuments(anyString(), anyString(), any()))
                .thenReturn(new RagService.RagAnswerResult("ಉತ್ತರ", List.of()));

        ResearchEvaluationResponseDTO r = service.evaluate("C", "ಭತ್ತಕ್ಕೆ ಎಷ್ಟು ಯೂರಿಯಾ?", "en", null, null, 6, 0.4);

        ArgumentCaptor<MetadataFilter> filter = ArgumentCaptor.forClass(MetadataFilter.class);
        verify(ragService, times(2)).retrieveOrThrow(anyString(), filter.capture(), eq(6), eq(0.4), eq(false));
        assertThat(filter.getAllValues().get(0).normalizedLanguage()).isEqualTo("kn");
        assertThat(filter.getAllValues().get(1).normalizedLanguage()).isNull();
        assertThat(r.retrievalLanguageFilter()).isEqualTo("kn");
        assertThat(r.crossLingualFallbackUsed()).isTrue();
        assertThat(r.topK()).isEqualTo(6);
        verify(ragService).answerFromDocuments(anyString(), eq("kn"), eq(List.of(en)));
    }

    @Test
    void modeC_filteredSearchFindsChunks_noFallback() {
        when(ragService.retrieveOrThrow(anyString(), any(MetadataFilter.class), anyInt(), anyDouble(), anyBoolean()))
                .thenReturn(List.of(doc("h1", "hi", 47)));
        when(ragService.answerFromDocuments(anyString(), anyString(), any()))
                .thenReturn(new RagService.RagAnswerResult("a", List.of()));

        ResearchEvaluationResponseDTO r = service.evaluate("C", "धान?", "hi", null, null, null, null);

        verify(ragService, times(1)).retrieveOrThrow(anyString(), any(), anyInt(), anyDouble(), anyBoolean());
        assertThat(r.crossLingualFallbackUsed()).isFalse();
    }

    @Test
    void modeA_doesNotRetrieve_andUsesTheExperimentAPrompt() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(any(String.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("  answer  ");

        ResearchEvaluationResponseDTO r = service.evaluate("A", "How much urea for paddy?", "en",
                null, null, null, null);

        verifyNoInteractions(ragService);
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(prompt.capture());
        assertThat(prompt.getValue()).endsWith("\n\nQuestion: How much urea for paddy?");
        assertThat(r.answer()).isEqualTo("answer");
        assertThat(r.citations()).isEmpty();
        assertThat(r.retrievalLanguageFilter()).isNull();
    }

    @Test
    void retrievalFailure_isThrown_notTurnedIntoEmptyResult() {
        when(ragService.retrieveOrThrow(anyString(), any(MetadataFilter.class), anyInt(), anyDouble(), anyBoolean()))
                .thenThrow(new IllegalStateException("embedding API down"));

        assertThatThrownBy(() -> service.evaluate("B", "q?", "en", null, null, null, null))
                .isInstanceOf(IllegalStateException.class);
        verify(ragService, never()).answerFromDocuments(anyString(), anyString(), any());
    }

    @Test
    void unknownMode_isRejected() {
        assertThatThrownBy(() -> service.evaluate("D", "q?", "en", null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
