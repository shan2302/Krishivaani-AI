package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.dto.ApiResponse;
import com.example.krishivaanibackend.dto.DocumentResponseDTO;
import com.example.krishivaanibackend.dto.DocumentUploadRequestDTO;
import com.example.krishivaanibackend.service.DocumentService;
import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    /**
     * POST /api/v1/documents/upload
     *
     * Uploads a new agricultural knowledge document.
     * - Persist to PostgreSQL (agricultural_documents table)
     * - Embeds into PgVector for RAG retrieval
     *
     * @param request JSON body with title, content, category, source
     * @return 201 Created with DocumentResponseDTO on success, or 400/500 on failure
     */

    @PostMapping("/upload")
    public ResponseEntity<ApiResponse<DocumentResponseDTO>> uploadDocument(@Valid @RequestBody DocumentUploadRequestDTO request){
        log.info("Document upload request received: title={}, category={}", request.getTitle(), request.getCategory());
        DocumentService.DocumentUploadResult result = documentService.uploadDocument(
                request.getTitle(),
                request.getContent(),
                request.getCategory(),
                request.getSource()
        );

        DocumentResponseDTO responseDTO = DocumentResponseDTO.from(
                result.document(),
                result.embeddingSuccess()
        );

        String message = result.embeddingSuccess()
                ? "Document uploaded and embedded successfully."
                : "Document saved to DB but embedding failed. You can retry embedding via /api/v1/ai/ingest.";

        log.info("Document upload complete: id={}, embeddingOk={}", responseDTO.getId(), result.embeddingSuccess());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(responseDTO, message));
    }
}
