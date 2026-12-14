package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.ResearchEvaluationResponseDTO;
import com.example.krishivaanibackend.dto.SourceCitationDTO;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

/**
 * KV-153 / KV-100 / KV-129 / KV-097: the three experiments of research/EXPERIMENTS.md, with the
 * retrieved chunks returned so retrieval metrics can be computed.
 *
 * <ul>
 *   <li>A: LLM only, same prompt as {@code POST /api/v1/experiments/llm-only}.</li>
 *   <li>B: RAG restricted to English chunks, no cross-lingual fallback.</li>
 *   <li>C: RAG filtered to the question's language, falling back to all languages when the
 *       filtered search is empty (the production chat behaviour).</li>
 * </ul>
 * In all three the answer is requested in the question's language, so only the retrieval differs.
 */
@Service
public class ResearchEvaluationService {

    public record RetrievalOutcome(List<Document> documents, String languageFilter, boolean fallbackUsed,
                                   long latencyMs) {}

    private final RagService ragService;
    private final ChatClient chatClient;
    private final LanguageDetectionService languageDetectionService;

    public ResearchEvaluationService(RagService ragService, ChatClient chatClient,
                                     LanguageDetectionService languageDetectionService) {
        this.ragService = ragService;
        this.chatClient = chatClient;
        this.languageDetectionService = languageDetectionService;
    }

    public RetrievalOutcome retrieve(String query, String languageFilter, String crop, String category,
                                     Integer topK, Double threshold, boolean crossLingualFallback) {
        int k = effectiveTopK(topK);
        double t = effectiveThreshold(threshold);
        MetadataFilter filter = MetadataFilter.of(languageFilter, crop, category);
        long start = System.nanoTime();
        List<Document> docs = ragService.retrieveOrThrow(query, filter, k, t, false);
        boolean fallbackUsed = false;
        if (docs.isEmpty() && crossLingualFallback && filter.normalizedLanguage() != null) {
            docs = ragService.retrieveOrThrow(query, filter.withoutLanguage(), k, t, false);
            fallbackUsed = true;
        }
        return new RetrievalOutcome(docs, filter.normalizedLanguage(), fallbackUsed, elapsedMs(start));
    }

    public ResearchEvaluationResponseDTO evaluate(String mode, String question, String requestedLanguage,
                                                  String crop, String category, Integer topK, Double threshold) {
        String m = mode == null ? "" : mode.trim().toUpperCase(Locale.ROOT);
        int k = effectiveTopK(topK);
        double t = effectiveThreshold(threshold);
        String lang = languageDetectionService.detect(question, requestedLanguage);
        long start = System.nanoTime();

        if ("A".equals(m)) {
            String answer = chatClient.prompt()
                    .user(languageDetectionService.instructionFor(lang) + "\n\nQuestion: " + question)
                    .call()
                    .content();
            return new ResearchEvaluationResponseDTO("A", lang, null, false, k, t,
                    answer != null ? answer.trim() : "", List.of(), 0, elapsedMs(start));
        }

        RetrievalOutcome retrieval = switch (m) {
            case "B" -> retrieve(question, "en", crop, category, k, t, false);
            case "C" -> retrieve(question, lang, crop, category, k, t, true);
            default -> throw new IllegalArgumentException("Mode must be one of: A, B, C");
        };
        RagService.RagAnswerResult result = ragService.answerFromDocuments(question, lang, retrieval.documents());
        List<SourceCitationDTO> citations = result.sources();
        return new ResearchEvaluationResponseDTO(m, lang, retrieval.languageFilter(), retrieval.fallbackUsed(),
                k, t, result.answer(), citations, retrieval.latencyMs(), elapsedMs(start));
    }

    private static int effectiveTopK(Integer topK) {
        return topK != null && topK > 0 ? topK : RagService.PRODUCTION_TOP_K;
    }

    private static double effectiveThreshold(Double threshold) {
        return threshold != null && threshold >= 0.0 && threshold <= 1.0
                ? threshold : RagService.PRODUCTION_SIMILARITY_THRESHOLD;
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
