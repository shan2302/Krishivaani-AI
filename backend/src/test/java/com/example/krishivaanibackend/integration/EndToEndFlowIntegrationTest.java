package com.example.krishivaanibackend.integration;

import com.example.krishivaanibackend.dto.ChatRequestDTO;
import com.example.krishivaanibackend.dto.LoginRequestDTO;
import com.example.krishivaanibackend.dto.QuestionRequestDTO;
import com.example.krishivaanibackend.dto.RegisterRequestDTO;
import com.example.krishivaanibackend.entity.User;
import com.example.krishivaanibackend.repository.UserRepository;
import com.example.krishivaanibackend.service.SpeechService;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-test.properties")
class EndToEndFlowIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    private final ObjectMapper mapper = new ObjectMapper();

    @MockitoBean private VectorStore vectorStore;
    @MockitoBean private ChatClient chatClient;
    @MockitoBean private SpeechService speechService;

    @Test
    void authThenVoiceTranscribeThenChatThenHistory() throws Exception {
        // 1. Register & obtain JWT
        RegisterRequestDTO reg = new RegisterRequestDTO();
        reg.setName("E2E Farmer");
        reg.setEmail("e2e-" + System.currentTimeMillis() + "@test.com");
        reg.setPassword("Password123");

        String authBody = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(reg)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = mapper.readTree(authBody).get("token").asText();

        // 2. Transcribe voice audio
        MockMultipartFile audio = new MockMultipartFile("audio", "voice.wav", "audio/wav", "WAVBYTES".getBytes());
        when(speechService.transcribe(any(), eq("en"))).thenReturn("How to irrigate cotton?");

        String voiceBody = mockMvc.perform(multipart("/api/v1/voice/transcribe")
                        .file(audio)
                        .param("language", "en")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String transcribedText = mapper.readTree(voiceBody).get("transcription").asText();

        // 3. Ask RAG Chat with transcribed text
        Document doc = Document.builder()
                .id("v-1")
                .text("Cotton needs 600-700 mm water/season via drip irrigation.")
                .metadata(Map.of("title", "Drip Irrigation for Cotton", "source", "TNAU", "chunkId", "2-chunk-0"))
                .score(0.92)
                .build();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc));

        ChatClient.ChatClientRequestSpec reqSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(reqSpec);
        when(reqSpec.user(anyString())).thenReturn(reqSpec);
        when(reqSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn("Use drip irrigation at 0.8 ETc.");

        ChatRequestDTO chatReq = new ChatRequestDTO(transcribedText, "en");
        chatReq.setSessionId("e2e-session");

        mockMvc.perform(post("/api/v1/chat/message")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(chatReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.answer").value("Use drip irrigation at 0.8 ETc."))
                .andExpect(jsonPath("$.data.sources[0].title").value("Drip Irrigation for Cotton"));

        // 4. Verify persisted session history
        mockMvc.perform(get("/api/v1/chat/history/sessions/e2e-session")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].query").value("How to irrigate cotton?"))
                .andExpect(jsonPath("$.data[0].userEmail").value(reg.getEmail()));
    }

    @Test
    void adminIngestKnowledgeSearchAiAskAndExperimentsEndToEnd() throws Exception {
        // 1. Seed & login ADMIN
        String adminEmail = "e2e-admin-" + System.currentTimeMillis() + "@test.com";
        User admin = new User();
        admin.setName("E2E Admin");
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode("AdminPass123"));
        admin.setRole("ADMIN");
        userRepository.save(admin);

        LoginRequestDTO loginReq = new LoginRequestDTO();
        loginReq.setEmail(adminEmail);
        loginReq.setPassword("AdminPass123");
        String loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String adminToken = mapper.readTree(loginRes).get("token").asText();

        // 2. Bulk ingest & multipart knowledge upload
        mockMvc.perform(post("/api/v1/ai/ingest")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        MockMultipartFile guide = new MockMultipartFile(
                "file", "wheat-guide.txt", "text/plain",
                "Wheat rust is managed with Propiconazole 25 EC at 1 ml/litre at flag-leaf stage.".getBytes()
        );
        mockMvc.perform(multipart("/api/v1/knowledge/upload")
                        .file(guide)
                        .param("title", "Wheat Guide")
                        .param("category", "pest-control")
                        .param("source", "ICAR")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Wheat Guide"));

        // 3. Mock VectorStore + ChatClient for search, /ai/ask, /chat, and experiments
        Document doc = Document.builder()
                .id("k-1")
                .text("Wheat rust is managed with Propiconazole 25 EC.")
                .metadata(Map.of("title", "Wheat Guide", "source", "ICAR", "language", "en", "chunkId", "1-chunk-0"))
                .score(0.95)
                .build();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc));

        ChatClient.ChatClientRequestSpec reqSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(reqSpec);
        when(reqSpec.user(anyString())).thenReturn(reqSpec);
        when(reqSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn("Apply Propiconazole 25 EC at 1 ml/litre.");

        mockMvc.perform(get("/api/v1/knowledge/search").param("query", "wheat rust"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalResults").value(1));

        mockMvc.perform(post("/api/v1/ai/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new QuestionRequestDTO("How to treat wheat rust?", "en"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.answer").value("Apply Propiconazole 25 EC at 1 ml/litre."));

        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new ChatRequestDTO("How to treat wheat rust?", "en"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sources[0].title").value("Wheat Guide"));

        // 4. Experiments A, B, C & logs
        ChatRequestDTO expReq = new ChatRequestDTO("गेहूं के रतुआ का इलाज?", "hi");
        mockMvc.perform(post("/api/v1/experiments/llm-only")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(expReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experimentType").value("A_LLM_ONLY"));

        mockMvc.perform(post("/api/v1/experiments/rag")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new ChatRequestDTO("How to treat wheat rust?", "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experimentType").value("B_RAG"))
                .andExpect(jsonPath("$.data.retrievedDocCount").value(1));

        mockMvc.perform(post("/api/v1/experiments/multilingual-rag")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(expReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experimentType").value("C_MULTILINGUAL_RAG"))
                .andExpect(jsonPath("$.data.language").value("hi"));

        mockMvc.perform(get("/api/v1/experiments/logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
    }
}
