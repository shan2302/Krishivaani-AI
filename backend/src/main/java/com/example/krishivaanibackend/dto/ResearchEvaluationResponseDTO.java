package com.example.krishivaanibackend.dto;

import java.util.List;

/**
 * KV-153 / KV-100 / KV-129 / KV-097: what the research harness records per question and experiment.
 * {@code retrievalLanguageFilter} is null when no language condition was applied (Experiment A, or
 * a retrieval across all languages); {@code crossLingualFallbackUsed} is true when the filtered
 * search found nothing and the search was repeated without the language condition.
 */
public record ResearchEvaluationResponseDTO(
        String mode,
        String questionLanguage,
        String retrievalLanguageFilter,
        boolean crossLingualFallbackUsed,
        int topK,
        double threshold,
        String answer,
        List<SourceCitationDTO> citations,
        long retrievalLatencyMs,
        long totalLatencyMs
) {}
