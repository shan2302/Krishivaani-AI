package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.EvaluationFeedbackRequestDTO;
import com.example.krishivaanibackend.entity.EvaluationFeedback;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.repository.EvaluationFeedbackRepository;
import com.example.krishivaanibackend.service.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EvaluationFeedbackController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class EvaluationFeedbackControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private EvaluationFeedbackRepository feedbackRepository;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void submitFeedback_validPayload_returns201() throws Exception {
        EvaluationFeedback saved = new EvaluationFeedback();
        saved.setQuery("How to treat wheat rust?");
        saved.setAnswer("Apply Propiconazole 25 EC.");
        saved.setLanguage("en");
        saved.setAccuracyRating(5);
        saved.setRelevanceRating(5);
        saved.setLanguageQualityRating(5);
        saved.setHallucinationObserved(false);

        when(feedbackRepository.save(any(EvaluationFeedback.class))).thenReturn(saved);

        EvaluationFeedbackRequestDTO req = new EvaluationFeedbackRequestDTO();
        req.setQuery("How to treat wheat rust?");
        req.setAnswer("Apply Propiconazole 25 EC.");
        req.setLanguage("en");
        req.setAccuracyRating(5);
        req.setRelevanceRating(5);
        req.setLanguageQualityRating(5);
        req.setHallucinationObserved(false);
        req.setComments("Accurate ICAR dosage");

        mockMvc.perform(post("/api/v1/feedback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accuracyRating").value(5))
                .andExpect(jsonPath("$.data.hallucinationObserved").value(false));
    }

    @Test
    void submitFeedback_outOfRangeRating_returns400() throws Exception {
        EvaluationFeedbackRequestDTO req = new EvaluationFeedbackRequestDTO();
        req.setQuery("Test query");
        req.setAnswer("Test answer");
        req.setLanguage("en");
        req.setAccuracyRating(7);
        req.setRelevanceRating(4);
        req.setLanguageQualityRating(4);

        mockMvc.perform(post("/api/v1/feedback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void getSummary_computesRealAggregates() throws Exception {
        EvaluationFeedback f1 = new EvaluationFeedback();
        f1.setAccuracyRating(5);
        f1.setRelevanceRating(4);
        f1.setLanguageQualityRating(5);
        f1.setHallucinationObserved(false);

        EvaluationFeedback f2 = new EvaluationFeedback();
        f2.setAccuracyRating(3);
        f2.setRelevanceRating(4);
        f2.setLanguageQualityRating(3);
        f2.setHallucinationObserved(true);

        when(feedbackRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(f1, f2));

        mockMvc.perform(get("/api/v1/feedback/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalResponsesEvaluated").value(2))
                .andExpect(jsonPath("$.data.hallucinationCount").value(1))
                .andExpect(jsonPath("$.data.hallucinationRatePercent").value(50.0))
                .andExpect(jsonPath("$.data.averageAccuracyRating").value(4.0));
    }
}
