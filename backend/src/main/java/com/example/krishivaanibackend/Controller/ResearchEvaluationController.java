package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.dto.ApiResponse;
import com.example.krishivaanibackend.dto.KnowledgeSearchResponseDTO;
import com.example.krishivaanibackend.dto.ResearchEvaluationRequestDTO;
import com.example.krishivaanibackend.dto.ResearchEvaluationResponseDTO;
import com.example.krishivaanibackend.dto.ResearchRetrievalRequestDTO;
import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.service.ResearchEvaluationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * KV-153 / KV-100 / KV-129 / KV-097: endpoints used by research/scripts/run_experiments.py.
 * Requires an authenticated user (no change to SecurityConfig). The existing
 * /api/v1/experiments endpoints are left as they are; see research/EXPERIMENTS.md for why the
 * harness needs these instead.
 */
@RestController
@RequestMapping("/api/v1/research")
public class ResearchEvaluationController {

    private final ResearchEvaluationService researchEvaluationService;

    public ResearchEvaluationController(ResearchEvaluationService researchEvaluationService) {
        this.researchEvaluationService = researchEvaluationService;
    }

    @PostMapping("/evaluate")
    public ResponseEntity<ApiResponse<ResearchEvaluationResponseDTO>> evaluate(
            @Valid @RequestBody ResearchEvaluationRequestDTO request) {
        ResearchEvaluationResponseDTO result = researchEvaluationService.evaluate(
                request.getMode(), request.getQuestion(), request.getLanguage(),
                request.getCrop(), request.getCategory(), request.getTopK(), request.getThreshold());
        return ResponseEntity.ok(ApiResponse.ok(result, "Experiment " + result.mode() + " completed."));
    }

    @PostMapping("/retrieve")
    public ResponseEntity<ApiResponse<KnowledgeSearchResponseDTO>> retrieve(
            @Valid @RequestBody ResearchRetrievalRequestDTO request) {
        ResearchEvaluationService.RetrievalOutcome outcome = researchEvaluationService.retrieve(
                request.getQuery(), request.getLanguageFilter(), request.getCrop(), request.getCategory(),
                request.getTopK(), request.getThreshold(), request.isCrossLingualFallback());
        List<SourceCitationDTO> citations = outcome.documents().stream().map(SourceCitationDTO::from).toList();
        String message = outcome.fallbackUsed()
                ? "Retrieval completed (cross-lingual fallback used)."
                : "Retrieval completed.";
        return ResponseEntity.ok(ApiResponse.ok(
                new KnowledgeSearchResponseDTO(request.getQuery(), citations.size(), citations), message));
    }
}
