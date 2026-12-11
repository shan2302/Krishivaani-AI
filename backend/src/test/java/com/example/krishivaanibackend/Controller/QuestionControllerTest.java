package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.AnswerRequestDTO;
import com.example.krishivaanibackend.dto.QuestionRequestDTO;
import com.example.krishivaanibackend.entity.Question;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.service.JwtService;
import com.example.krishivaanibackend.service.QuestionService;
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
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(QuestionController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class QuestionControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @MockitoBean private QuestionService questionService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void submitQuestion_valid_returns201() throws Exception {
        Question q = new Question("What fertilizer for rice?", "en");
        when(questionService.submitQuestion("What fertilizer for rice?", "en")).thenReturn(q);

        mockMvc.perform(post("/api/v1/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new QuestionRequestDTO("What fertilizer for rice?", "en"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("What fertilizer for rice?"));
    }

    @Test
    void getAllAndById_returnExpectedResponses() throws Exception {
        Question q = new Question("How to irrigate cotton?", "en");
        when(questionService.getAllQuestions()).thenReturn(List.of(q));
        when(questionService.getQuestionById(1L)).thenReturn(Optional.of(q));
        when(questionService.getQuestionById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("How to irrigate cotton?"));

        mockMvc.perform(get("/api/v1/questions/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("en"));

        mockMvc.perform(get("/api/v1/questions/99"))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateAnswer_and_deleteQuestion_workAsExpected() throws Exception {
        Question updated = new Question("How to irrigate cotton?", "en");
        updated.setAnswer("Use drip irrigation.");
        AnswerRequestDTO ans = new AnswerRequestDTO();
        ans.setAnswer("Use drip irrigation.");

        when(questionService.updateAnswer(1L, "Use drip irrigation.")).thenReturn(updated);
        when(questionService.exists(1L)).thenReturn(true);
        when(questionService.exists(99L)).thenReturn(false);

        mockMvc.perform(patch("/api/v1/questions/1/answer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(ans)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answer").value("Use drip irrigation."));

        mockMvc.perform(delete("/api/v1/questions/1")).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/questions/99")).andExpect(status().isNotFound());
    }
}
