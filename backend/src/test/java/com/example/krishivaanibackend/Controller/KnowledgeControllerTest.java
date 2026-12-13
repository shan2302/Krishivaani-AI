package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
import com.example.krishivaanibackend.service.JwtService;
import com.example.krishivaanibackend.service.KnowledgeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(KnowledgeController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class KnowledgeControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private KnowledgeService knowledgeService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void uploadKnowledgeFile_returns201() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "guide.txt", "text/plain", "Wheat guide".getBytes());
        AgriculturalDocument doc = new AgriculturalDocument("Wheat", "Wheat guide", "crop", "ICAR");
        when(knowledgeService.ingestFile(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new KnowledgeService.IngestResult(doc, 2));

        mockMvc.perform(multipart("/api/v1/knowledge/upload").file(file).param("title", "Wheat"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.title").value("Wheat"))
                .andExpect(jsonPath("$.data.chunksStored").value(2));
    }

    @Test
    void uploadKnowledgeFile_whenIngestionFails_returns422() throws Exception {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);
        when(knowledgeService.ingestFile(any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new KnowledgeIngestionException("File must not be null or empty."));

        mockMvc.perform(multipart("/api/v1/knowledge/upload").file(emptyFile))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    void searchKnowledge_returnsCitations() throws Exception {
        SourceCitationDTO citation = new SourceCitationDTO();
        citation.setTitle("Wheat Rust Control");
        citation.setSource("ICAR");
        citation.setLanguage("en");
        when(knowledgeService.retrieveCitations(eq("wheat rust"), eq(4), eq(0.3), any())).thenReturn(List.of(citation));

        mockMvc.perform(get("/api/v1/knowledge/search").param("query", "wheat rust"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalResults").value(1))
                .andExpect(jsonPath("$.data.citations[0].title").value("Wheat Rust Control"));
    }

    @Test
    void searchKnowledge_blankQuery_returns400() throws Exception {
        when(knowledgeService.retrieveCitations(eq("  "), anyInt(), anyDouble(), any()))
                .thenThrow(new IllegalArgumentException("Search query must not be null or blank."));

        mockMvc.perform(get("/api/v1/knowledge/search").param("query", "  "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
