package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.ResearchEvaluationResponseDTO;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.service.JwtService;
import com.example.krishivaanibackend.service.ResearchEvaluationService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ResearchEvaluationController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class ResearchEvaluationControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ResearchEvaluationService researchEvaluationService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void evaluate_returnsAnswerAndRetrievalTrace() throws Exception {
        when(researchEvaluationService.evaluate(eq("B"), any(), eq("hi"), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(new ResearchEvaluationResponseDTO("B", "hi", "en", false, 4, 0.3, "उत्तर",
                        List.of(), 120, 900));

        mockMvc.perform(post("/api/v1/research/evaluate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"धान?\",\"language\":\"hi\",\"mode\":\"B\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode").value("B"))
                .andExpect(jsonPath("$.data.retrievalLanguageFilter").value("en"))
                .andExpect(jsonPath("$.data.crossLingualFallbackUsed").value(false))
                .andExpect(jsonPath("$.data.totalLatencyMs").value(900));
    }

    @Test
    void evaluate_rejectsUnknownMode() throws Exception {
        mockMvc.perform(post("/api/v1/research/evaluate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"q?\",\"mode\":\"D\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(researchEvaluationService);
    }

    @Test
    void retrieve_returnsCitationsWithPageAndLanguage() throws Exception {
        Document d = Document.builder().id("c1").text("Apply 120 kg N/ha")
                .metadata(Map.of("title", "ICAR", "language", "en", "page", 24, "chunkId", "c1")).score(0.71).build();
        when(researchEvaluationService.retrieve(eq("urea"), eq("en"), isNull(), isNull(), eq(8), isNull(), anyBoolean()))
                .thenReturn(new ResearchEvaluationService.RetrievalOutcome(List.of(d), "en", false, 40));

        mockMvc.perform(post("/api/v1/research/retrieve").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"urea\",\"languageFilter\":\"en\",\"topK\":8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalResults").value(1))
                .andExpect(jsonPath("$.data.citations[0].page").value(24))
                .andExpect(jsonPath("$.data.citations[0].language").value("en"));
    }

    @Test
    void retrieve_rejectsTopKAboveLimit() throws Exception {
        mockMvc.perform(post("/api/v1/research/retrieve").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"urea\",\"topK\":50}"))
                .andExpect(status().isBadRequest());
    }
}
