package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.ChatRequestDTO;
import com.example.krishivaanibackend.entity.ExperimentLog;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.service.ExperimentLoggingService;
import com.example.krishivaanibackend.service.JwtService;
import com.example.krishivaanibackend.service.LanguageDetectionService;
import com.example.krishivaanibackend.service.RagService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ExperimentController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class ExperimentControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @MockitoBean private ChatClient chatClient;
    @MockitoBean private RagService ragService;
    @MockitoBean private LanguageDetectionService languageDetectionService;
    @MockitoBean private ExperimentLoggingService loggingService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void runExperiments_llmOnly_rag_multilingual_and_logs_return200() throws Exception {
        when(languageDetectionService.detect(any(), any())).thenReturn("hi");
        when(loggingService.measureAndLog(eq("A_LLM_ONLY"), any(), any(), any()))
                .thenReturn(new ExperimentLog("A_LLM_ONLY", "Wheat?", "hi", "Baseline", 120L, 0));
        when(loggingService.measureAndLog(eq("B_RAG"), any(), any(), any()))
                .thenReturn(new ExperimentLog("B_RAG", "Wheat?", "en", "RAG Answer", 150L, 2));
        when(loggingService.measureAndLog(eq("C_MULTILINGUAL_RAG"), any(), any(), any()))
                .thenReturn(new ExperimentLog("C_MULTILINGUAL_RAG", "Wheat?", "hi", "Hindi RAG", 180L, 2));
        when(loggingService.getAllLogs(null)).thenReturn(List.of(
                new ExperimentLog("B_RAG", "Wheat?", "en", "RAG Answer", 150L, 2)
        ));

        String body = mapper.writeValueAsString(new ChatRequestDTO("Wheat rust cure?", "hi"));

        mockMvc.perform(post("/api/v1/experiments/llm-only").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experimentType").value("A_LLM_ONLY"));

        mockMvc.perform(post("/api/v1/experiments/rag").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.retrievedDocCount").value(2));

        mockMvc.perform(post("/api/v1/experiments/multilingual-rag").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.experimentType").value("C_MULTILINGUAL_RAG"));

        mockMvc.perform(get("/api/v1/experiments/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].experimentType").value("B_RAG"));
    }
}
