package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.DocumentUploadRequestDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.service.DocumentService;
import com.example.krishivaanibackend.service.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
@AutoConfigureMockMvc(addFilters = false) // bypass Spring Security filters in unit tests
@Import(GlobalExceptionHandler.class)
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private DocumentService documentService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    @DisplayName("POST /api/v1/documents/upload - Success with embedding returns 201 Created")
    void uploadDocument_returnsCreated() throws Exception {
        AgriculturalDocument fakeDoc = new AgriculturalDocument(
                "Test Doc", "Test content about farming", "soil-health", "Test Source");
        DocumentService.DocumentUploadResult fakeResult =
                new DocumentService.DocumentUploadResult(fakeDoc, true);

        when(documentService.uploadDocument(any(), any(), any(), any()))
                .thenReturn(fakeResult);

        DocumentUploadRequestDTO req = new DocumentUploadRequestDTO(
                "Test Doc", "Test content about farming", "soil-health", "Test Source");

        mockMvc.perform(post("/api/v1/documents/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.title").value("Test Doc"))
                .andExpect(jsonPath("$.data.category").value("soil-health"))
                .andExpect(jsonPath("$.data.contentLength").value(26))
                .andExpect(jsonPath("$.data.embeddingStored").value(true))
                .andExpect(jsonPath("$.message").value("Document uploaded and embedded successfully."));
    }

    @Test
    @DisplayName("POST /api/v1/documents/upload - Embedding failure still returns 201 with fallback message")
    void uploadDocument_embeddingFails_stillReturnsCreated() throws Exception {
        AgriculturalDocument fakeDoc = new AgriculturalDocument(
                "Test Doc", "Test content about farming", "soil-health", "Test Source");
        DocumentService.DocumentUploadResult fakeResult =
                new DocumentService.DocumentUploadResult(fakeDoc, false);

        when(documentService.uploadDocument(any(), any(), any(), any()))
                .thenReturn(fakeResult);

        DocumentUploadRequestDTO req = new DocumentUploadRequestDTO(
                "Test Doc", "Test content about farming", "soil-health", "Test Source");

        mockMvc.perform(post("/api/v1/documents/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.embeddingStored").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Document saved to DB but embedding failed. You can retry embedding via /api/v1/ai/ingest."));
    }

    @Test
    @DisplayName("POST /api/v1/documents/upload - Blank title returns 400 Bad Request")
    void uploadDocument_blankTitle_returns400() throws Exception {
        DocumentUploadRequestDTO req = new DocumentUploadRequestDTO();
        req.setTitle("");
        req.setContent("Some content");

        mockMvc.perform(post("/api/v1/documents/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));

        verifyNoInteractions(documentService);
    }

    @Test
    @DisplayName("POST /api/v1/documents/upload - Blank content returns 400 Bad Request")
    void uploadDocument_blankContent_returns400() throws Exception {
        DocumentUploadRequestDTO req = new DocumentUploadRequestDTO();
        req.setTitle("Valid Title");
        req.setContent("   ");

        mockMvc.perform(post("/api/v1/documents/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(documentService);
    }
}
