package com.example.krishivaanibackend.integration;

import com.example.krishivaanibackend.dto.ChatRequestDTO;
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

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-test.properties")
class RagPipelineIntegrationTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private VectorStore vectorStore;
    @MockitoBean private ChatClient chatClient;

    private void mockLlm(String output) {
        ChatClient.ChatClientRequestSpec reqSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(reqSpec);
        when(reqSpec.user(anyString())).thenReturn(reqSpec);
        when(reqSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn(output);
    }

    @Test
    void endToEndChatMessage_persistsHistoryAndReturnsCitations() throws Exception {
        Document retrieved = Document.builder()
                .id("chunk-1")
                .text("Wheat rust is treated with Propiconazole 25 EC at 1 ml/litre.")
                .metadata(Map.of("title", "Wheat Rust Control", "source", "ICAR", "language", "en", "chunkId", "1-chunk-0"))
                .score(0.91)
                .build();

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(retrieved));
        mockLlm("* Spray Propiconazole 25 EC at 1 ml/litre.");

        ChatRequestDTO req = new ChatRequestDTO("How to treat wheat rust?", "en");
        req.setSessionId("rag-int-sess");

        mockMvc.perform(post("/api/v1/chat/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value("* Spray Propiconazole 25 EC at 1 ml/litre."))
                .andExpect(jsonPath("$.data.sources[0].title").value("Wheat Rust Control"))
                .andExpect(jsonPath("$.data.sources[0].language").value("en"));

        mockMvc.perform(get("/api/v1/chat/history/sessions/rag-int-sess"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].query").value("How to treat wheat rust?"))
                .andExpect(jsonPath("$.data[0].language").value("en"));
    }

    @Test
    void endToEndChatMessage_hindiAndEmptyFallback_succeeds() throws Exception {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        mockLlm("* सामान्य सलाह: फसल की नियमित निगरानी करें।");

        mockMvc.perform(post("/api/v1/chat/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatRequestDTO("गेहूं के रतुआ का इलाज?", "hi"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.language").value("hi"))
                .andExpect(jsonPath("$.data.sources").isEmpty());
    }

    @Test
    void endToEndChatMessage_invalidLanguage_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/chat/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatRequestDTO("How to treat wheat rust?", "fr"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
