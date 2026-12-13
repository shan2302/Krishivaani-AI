package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.dto.ApiResponse;
import com.example.krishivaanibackend.dto.KnowledgeSearchResponseDTO;
import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.service.KnowledgeService;
import com.example.krishivaanibackend.service.MetadataFilter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {
    private final KnowledgeService knowledgeService;
    public KnowledgeController(KnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @PostMapping(value = "/upload",consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String,Object>>> uploadKnowledgeFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", required = false)
            String title,
            @RequestParam(value = "category", required = false)
            String category,
            @RequestParam(value = "source", required = false)
            String source,
            @RequestParam(value = "sourceUrl", required = false)
            String sourceUrl,
            @RequestParam(value = "language", required = false)
            String language,
            @RequestParam(value = "crop", required = false)
            String crop
    ){
        KnowledgeService.IngestResult result =
                knowledgeService.ingestFile(file, title, category, source, sourceUrl, language, crop);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("documentId", result.document().getId());
        payload.put("title", result.document().getTitle());
        payload.put("chunksStored", result.chunksStored());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(payload, "Document ingested into knowledge base."));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<KnowledgeSearchResponseDTO>> searchKnowledge(
            @RequestParam("query") String query,
            @RequestParam(value = "topK", defaultValue = "4") int topK,
            @RequestParam(value = "threshold", defaultValue = "0.3") double threshold,
            @RequestParam(value = "language", required = false) String language,
            @RequestParam(value = "crop", required = false) String crop,
            @RequestParam(value = "category", required = false) String category
    ) {
        List<SourceCitationDTO> citations = knowledgeService.retrieveCitations(
                query, topK, threshold, MetadataFilter.of(language, crop, category));
        KnowledgeSearchResponseDTO response = new KnowledgeSearchResponseDTO(query, citations.size(), citations);
        return ResponseEntity.ok(ApiResponse.ok(response, "Knowledge search completed."));
    }
}

