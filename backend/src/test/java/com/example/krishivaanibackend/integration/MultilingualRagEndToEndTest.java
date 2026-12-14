package com.example.krishivaanibackend.integration;

import com.example.krishivaanibackend.dto.ChatRequestDTO;
import com.example.krishivaanibackend.dto.RegisterRequestDTO;
import com.example.krishivaanibackend.dto.ResearchEvaluationRequestDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end verification of Hindi (KV-102, KV-104, KV-107) and Kannada (KV-103, KV-105, KV-108)
 * RAG query-answer flows over 20 real Hindi and 20 real Kannada evaluation questions.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-test.properties")
class MultilingualRagEndToEndTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @MockitoBean private VectorStore vectorStore;
    @MockitoBean private ChatClient chatClient;

    private String registerUser(String prefix) throws Exception {
        RegisterRequestDTO reg = new RegisterRequestDTO();
        reg.setName(prefix + " Farmer");
        reg.setEmail(prefix + "-" + System.currentTimeMillis() + "@test.com");
        reg.setPassword("Password123");
        String body = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(reg)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("token").asText();
    }

    private List<String> loadSampleQuestions(String fileName, int limit) throws Exception {
        Path csvPath = Path.of("..", "docs", "research", "datasets", fileName);
        assertThat(csvPath).exists();
        List<String> lines = Files.readAllLines(csvPath, StandardCharsets.UTF_8);
        List<String> questions = new ArrayList<>();
        for (int i = 1; i < lines.size() && questions.size() < limit; i++) {
            String row = lines.get(i);
            if (row.isBlank()) continue;
            // Column 4 (0-indexed) in eval_{hi,kn}.csv is 'question', handling CSV quotes
            List<String> cols = parseCsvLine(row);
            if (cols.size() >= 5 && !cols.get(4).isBlank()) {
                questions.add(cols.get(4));
            }
        }
        assertThat(questions).hasSize(limit);
        return questions;
    }

    private static List<String> parseCsvLine(String line) {
        List<String> cols = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                cols.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        cols.add(cur.toString());
        return cols;
    }

    @Test
    void hindiRag_twentyQuestionsEndToEnd_detectsHindiAndPreservesDevanagariPromptAndCitations() throws Exception {
        String token = registerUser("hi-rag");
        List<String> hindiQuestions = loadSampleQuestions("eval_hi.csv", 20);

        Document hiDoc = Document.builder()
                .id("hi-chunk-1")
                .text("धान की नर्सरी और रोपाई के समय संतुलित नाइट्रोजन, फॉस्फोरस और पोटाश का प्रयोग करें।")
                .metadata(Map.of("title", "ICAR Kharif Agro-Advisories - Hindi", "source", "ICAR", "language", "hi", "page", 22))
                .score(0.91)
                .build();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(hiDoc));

        List<String> capturedPrompts = new ArrayList<>();
        ChatClient.ChatClientRequestSpec reqSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(reqSpec);
        when(reqSpec.user(anyString())).thenAnswer(inv -> {
            capturedPrompts.add(inv.getArgument(0));
            return reqSpec;
        });
        when(reqSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn("* दिए गए संदर्भ के अनुसार संतुलित उर्वरक और समय पर सिंचाई करें।");

        String sessionId = "kv107-hi-session";
        for (String q : hindiQuestions) {
            ChatRequestDTO chatReq = new ChatRequestDTO(q, "hi");
            chatReq.setSessionId(sessionId);
            mockMvc.perform(post("/api/v1/chat/message")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsString(chatReq)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.language").value("hi"))
                    .andExpect(jsonPath("$.data.sources[0].title").value("ICAR Kharif Agro-Advisories - Hindi"));
        }

        // Also verify Mode C research evaluation endpoint on Hindi query
        ResearchEvaluationRequestDTO evalReq = new ResearchEvaluationRequestDTO();
        evalReq.setMode("C");
        evalReq.setQuestion(hindiQuestions.get(0));
        evalReq.setLanguage("hi");
        mockMvc.perform(post("/api/v1/research/evaluate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(evalReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questionLanguage").value("hi"))
                .andExpect(jsonPath("$.data.retrievalLanguageFilter").value("hi"));

        mockMvc.perform(get("/api/v1/chat/history/sessions/" + sessionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(20));

        assertThat(capturedPrompts).hasSize(21);
        assertThat(capturedPrompts).allSatisfy(p -> {
            assertThat(p).contains("हिंदी (देवनागरी लिपि)");
            assertThat(p).contains("केवल दिए गए कृषि संदर्भ के आधार पर ही उत्तर दें");
        });
    }

    @Test
    void kannadaRag_twentyQuestionsEndToEnd_detectsKannadaAndPreservesKannadaPromptAndCitations() throws Exception {
        String token = registerUser("kn-rag");
        List<String> kannadaQuestions = loadSampleQuestions("eval_kn.csv", 20);

        Document knDoc = Document.builder()
                .id("kn-chunk-1")
                .text("ರಾಗಿ ಮತ್ತು ಭತ್ತದ ಬೆಳೆಗಳಿಗೆ ಮಣ್ಣು ಪರೀಕ್ಷೆಯ ಆಧಾರದ ಮೇಲೆ ಸಮತೋಲಿತ ಗೊಬ್ಬರ ಬಳಸಿ.")
                .metadata(Map.of("title", "ICAR Kharif Agro-Advisories - Kannada", "source", "ICAR", "language", "kn", "page", 240))
                .score(0.89)
                .build();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(knDoc));

        List<String> capturedPrompts = new ArrayList<>();
        ChatClient.ChatClientRequestSpec reqSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(reqSpec);
        when(reqSpec.user(anyString())).thenAnswer(inv -> {
            capturedPrompts.add(inv.getArgument(0));
            return reqSpec;
        });
        when(reqSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn("* ನೀಡಿರುವ ಮಾಹಿತಿಯ ಪ್ರಕಾರ ಮಣ್ಣು ಪರೀಕ್ಷೆ ಆಧರಿಸಿ ಸಮತೋಲಿತ ಗೊಬ್ಬರ ನೀಡಿ.");

        String sessionId = "kv108-kn-session";
        for (String q : kannadaQuestions) {
            ChatRequestDTO chatReq = new ChatRequestDTO(q, "kn");
            chatReq.setSessionId(sessionId);
            mockMvc.perform(post("/api/v1/chat/message")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsString(chatReq)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.language").value("kn"))
                    .andExpect(jsonPath("$.data.sources[0].title").value("ICAR Kharif Agro-Advisories - Kannada"));
        }

        ResearchEvaluationRequestDTO evalReq = new ResearchEvaluationRequestDTO();
        evalReq.setMode("C");
        evalReq.setQuestion(kannadaQuestions.get(0));
        evalReq.setLanguage("kn");
        mockMvc.perform(post("/api/v1/research/evaluate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(evalReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questionLanguage").value("kn"))
                .andExpect(jsonPath("$.data.retrievalLanguageFilter").value("kn"));

        mockMvc.perform(get("/api/v1/chat/history/sessions/" + sessionId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(20));

        assertThat(capturedPrompts).hasSize(21);
        assertThat(capturedPrompts).allSatisfy(p -> {
            assertThat(p).contains("ಸರಳ ಕನ್ನಡದಲ್ಲಿ ನೀಡಿ");
            assertThat(p).contains("ನೀಡಿರುವ ಕೃಷಿ ಮಾಹಿತಿಯ ಆಧಾರದ ಮೇಲೆ ಮಾತ್ರ ಉತ್ತರಿಸಿ");
        });
    }
}
