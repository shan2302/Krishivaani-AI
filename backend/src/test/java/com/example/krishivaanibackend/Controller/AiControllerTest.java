package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.QuestionRequestDTO;
import com.example.krishivaanibackend.entity.Question;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AiController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class AiControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @MockitoBean private QuestionService questionService;
    @MockitoBean private RagService ragService;
    @MockitoBean private EmbeddingService embeddingService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void ask_returns201WithRagAnswer() throws Exception {
        Question saved = new Question("How to control wheat rust?", "en");
        Question answered = new Question("How to control wheat rust?", "en");
        answered.setAnswer("Spray Propiconazole.");

        when(questionService.submitQuestion("How to control wheat rust?", "en")).thenReturn(saved);
        when(ragService.answerWithRag("How to control wheat rust?", "en")).thenReturn("Spray Propiconazole.");
        when(questionService.updateAnswer(null, "Spray Propiconazole.")).thenReturn(answered);

        mockMvc.perform(post("/api/v1/ai/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new QuestionRequestDTO("How to control wheat rust?", "en"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value("Spray Propiconazole."));
    }

    @Test
    void ingest_returnsEmbeddedDocumentCount() throws Exception {
        when(embeddingService.embedAll()).thenReturn(4);

        mockMvc.perform(post("/api/v1/ai/ingest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Successfully embedded 4 documents into vector store"));
    }
}
