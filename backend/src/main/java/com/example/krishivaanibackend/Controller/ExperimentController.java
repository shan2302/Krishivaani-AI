package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.dto.ApiResponse;
import com.example.krishivaanibackend.dto.ChatRequestDTO;
import com.example.krishivaanibackend.entity.ExperimentLog;
import com.example.krishivaanibackend.service.ExperimentLoggingService;
import com.example.krishivaanibackend.service.LanguageDetectionService;
import com.example.krishivaanibackend.service.RagService;
import jakarta.validation.Valid;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/experiments")
public class ExperimentController {

    private final ChatClient chatClient;
    private final RagService ragService;
    private final LanguageDetectionService languageDetectionService;
    private final ExperimentLoggingService loggingService;

    public ExperimentController(
            ChatClient chatClient,
            RagService ragService,
            LanguageDetectionService languageDetectionService,
            ExperimentLoggingService loggingService
    ) {
        this.chatClient = chatClient;
        this.ragService = ragService;
        this.languageDetectionService = languageDetectionService;
        this.loggingService = loggingService;
    }

    /** KV-144: Experiment A — LLM-Only baseline (no RAG retrieval). */
    @PostMapping("/llm-only")
    public ResponseEntity<ApiResponse<ExperimentLog>> runLlmOnly(@Valid @RequestBody ChatRequestDTO request) {
        String lang = languageDetectionService.detect(request.getContent(), request.getLanguage());
        ExperimentLog logEntry = loggingService.measureAndLog("A_LLM_ONLY", request.getContent(), lang, () -> {
            String answer = chatClient.prompt()
                    .user(languageDetectionService.instructionFor(lang) + "\n\nQuestion: " + request.getContent())
                    .call()
                    .content();
            return new ExperimentLoggingService.ExperimentExecution(answer != null ? answer.trim() : "", 0);
        });
        return ResponseEntity.ok(ApiResponse.ok(logEntry, "Experiment A (LLM-Only) completed."));
    }

    /** KV-145: Experiment B — Standard English RAG endpoint. */
    @PostMapping("/rag")
    public ResponseEntity<ApiResponse<ExperimentLog>> runRag(@Valid @RequestBody ChatRequestDTO request) {
        ExperimentLog logEntry = loggingService.measureAndLog("B_RAG", request.getContent(), "en", () -> {
            RagService.RagAnswerResult res = ragService.answerWithCitations(request.getContent(), "en");
            return new ExperimentLoggingService.ExperimentExecution(res.answer(), res.sources().size());
        });
        return ResponseEntity.ok(ApiResponse.ok(logEntry, "Experiment B (RAG) completed."));
    }

    /** KV-146: Experiment C — Multilingual RAG endpoint (EN/HI/KN). */
    @PostMapping("/multilingual-rag")
    public ResponseEntity<ApiResponse<ExperimentLog>> runMultilingualRag(@Valid @RequestBody ChatRequestDTO request) {
        String detected = languageDetectionService.detect(request.getContent(), request.getLanguage());
        ExperimentLog logEntry = loggingService.measureAndLog("C_MULTILINGUAL_RAG", request.getContent(), detected, () -> {
            RagService.RagAnswerResult res = ragService.answerWithCitations(request.getContent(), detected);
            return new ExperimentLoggingService.ExperimentExecution(res.answer(), res.sources().size());
        });
        return ResponseEntity.ok(ApiResponse.ok(logEntry, "Experiment C (Multilingual RAG) completed."));
    }

    /** KV-147: Fetch recorded experiment metrics. */
    @GetMapping("/logs")
    public ResponseEntity<ApiResponse<List<ExperimentLog>>> getLogs(
            @RequestParam(value = "type", required = false) String type
    ) {
        return ResponseEntity.ok(ApiResponse.ok(loggingService.getAllLogs(type), "Experiment logs retrieved."));
    }
}
