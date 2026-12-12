package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.dto.ApiResponse;
import com.example.krishivaanibackend.dto.EvaluationFeedbackRequestDTO;
import com.example.krishivaanibackend.entity.EvaluationFeedback;
import com.example.krishivaanibackend.repository.EvaluationFeedbackRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/feedback")
public class EvaluationFeedbackController {

    private final EvaluationFeedbackRepository feedbackRepository;

    public EvaluationFeedbackController(EvaluationFeedbackRepository feedbackRepository) {
        this.feedbackRepository = feedbackRepository;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<EvaluationFeedback>> submitFeedback(
            @Valid @RequestBody EvaluationFeedbackRequestDTO dto,
            Authentication authentication
    ) {
        EvaluationFeedback entity = new EvaluationFeedback();
        entity.setUserEmail(authentication != null ? authentication.getName() : null);
        entity.setQuestionId(dto.getQuestionId());
        entity.setQuery(dto.getQuery().trim());
        entity.setAnswer(dto.getAnswer().trim());
        entity.setLanguage(dto.getLanguage() != null ? dto.getLanguage() : "en");
        entity.setExperimentMode(dto.getExperimentMode() != null ? dto.getExperimentMode() : "RAG");
        entity.setAccuracyRating(dto.getAccuracyRating());
        entity.setRelevanceRating(dto.getRelevanceRating());
        entity.setLanguageQualityRating(dto.getLanguageQualityRating());
        entity.setHallucinationObserved(dto.isHallucinationObserved());
        entity.setComments(dto.getComments() != null ? dto.getComments().trim() : null);

        EvaluationFeedback saved = feedbackRepository.save(entity);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(saved, "Evaluation feedback recorded successfully"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<EvaluationFeedback>>> listFeedback(
            @RequestParam(value = "language", required = false) String language
    ) {
        List<EvaluationFeedback> entries = (language != null && !language.isBlank())
                ? feedbackRepository.findByLanguageOrderByCreatedAtDesc(language.trim().toLowerCase())
                : feedbackRepository.findAllByOrderByCreatedAtDesc();
        return ResponseEntity.ok(ApiResponse.ok(entries, "Evaluation feedback retrieved successfully"));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSummary() {
        List<EvaluationFeedback> all = feedbackRepository.findAllByOrderByCreatedAtDesc();
        int total = all.size();
        long hallucinations = all.stream().filter(EvaluationFeedback::isHallucinationObserved).count();
        double avgAccuracy = all.stream().mapToInt(EvaluationFeedback::getAccuracyRating).average().orElse(0.0);
        double avgRelevance = all.stream().mapToInt(EvaluationFeedback::getRelevanceRating).average().orElse(0.0);
        double avgLanguageQuality = all.stream().mapToInt(EvaluationFeedback::getLanguageQualityRating).average().orElse(0.0);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalResponsesEvaluated", total);
        summary.put("hallucinationCount", hallucinations);
        summary.put("hallucinationRatePercent", total > 0 ? Math.round((hallucinations * 10000.0) / total) / 100.0 : 0.0);
        summary.put("averageAccuracyRating", Math.round(avgAccuracy * 100.0) / 100.0);
        summary.put("averageRelevanceRating", Math.round(avgRelevance * 100.0) / 100.0);
        summary.put("averageLanguageQualityRating", Math.round(avgLanguageQuality * 100.0) / 100.0);

        return ResponseEntity.ok(ApiResponse.ok(summary, "Evaluation summary retrieved successfully"));
    }
}
