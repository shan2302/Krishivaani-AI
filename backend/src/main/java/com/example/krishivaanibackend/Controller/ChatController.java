package com.example.krishivaanibackend.Controller;


import com.example.krishivaanibackend.dto.ApiResponse;
import com.example.krishivaanibackend.dto.ChatRequestDTO;
import com.example.krishivaanibackend.dto.ChatResponseDTO;
import com.example.krishivaanibackend.entity.ChatHistory;
import com.example.krishivaanibackend.entity.Question;
import com.example.krishivaanibackend.exception.ResourceNotFoundException;
import com.example.krishivaanibackend.service.ChatHistoryService;
import com.example.krishivaanibackend.service.QuestionService;
import com.example.krishivaanibackend.service.RagService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final QuestionService questionService;
    private final RagService ragService;
    private final ChatHistoryService chatHistoryService;

    public ChatController(QuestionService questionService, RagService ragService) {
        this(questionService, ragService, null);
    }

    @Autowired
    public ChatController(
            QuestionService questionService,
            RagService ragService,
            ChatHistoryService chatHistoryService
    ) {
        this.questionService = questionService;
        this.ragService = ragService;
        this.chatHistoryService = chatHistoryService;
    }
    /**
     * POST /api/v1/chat/message
     * (Also maps to POST /api/v1/chat for RESTful convenience)
     *
     * Processes a farmer's question:
     * 1. Saves question to PostgreSQL.
     * 2. Executes RAG query against PgVector and Groq LLM.
     * 3. Updates record with generated answer.
     * 4. Returns 201 Created with structured ApiResponse.
     */
    @PostMapping({"","/message"})
    public ResponseEntity<ApiResponse<ChatResponseDTO>> sendMessage(
            @Valid @RequestBody ChatRequestDTO request,
            Authentication authentication
            ){
        log.info("Received chat message in language [{}]: {}", request.getLanguage(), request.getContent());

//        1. Execute RAG pipeline first so failed AI calls do not leave orphaned unanswered DB rows
        RagService.RagAnswerResult ragResult = ragService.answerWithCitations(
                request.getContent(),
                request.getLanguage()
        );

//        2. Save question & AI-generated answer in DB
        Question saved = questionService.submitQuestion(
                request.getContent(),
                request.getLanguage()
        );
        Question updated = questionService.updateAnswer(
                saved.getId(),
                ragResult.answer()
        );

//        3b. Persist to chat_history table for user/session history
        if (chatHistoryService != null) {
            String userEmail = authentication != null ? authentication.getName() : null;
            chatHistoryService.saveEntry(
                    userEmail,
                    request.getSessionId(),
                    request.getContent(),
                    ragResult.answer(),
                    request.getLanguage()
            );
        }

//        4. Return structured API response
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(
                        ChatResponseDTO.from(updated, ragResult.sources()),
                        "Answer generated successfully"
                ));
    }


    /**
     * GET /api/v1/chat/history
     * Retrieves all past questions and answers for the farmer.
     */

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<List<ChatResponseDTO>>> getChatHistory(){
        List<ChatResponseDTO> history = questionService.getAllQuestions()
                .stream()
                .map(ChatResponseDTO::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(history, "Chat history retrieved successfully"));
    }

    /**
     * GET /api/v1/chat/history/{id}
     * Retrieves a single chat message by ID
     */
    @GetMapping("/history/{id}")
    public ResponseEntity<ApiResponse<ChatResponseDTO>> getMessageById(@PathVariable Long id){
        Question q = questionService.getQuestionById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Chat message",id));
        return ResponseEntity.ok(ApiResponse.ok(ChatResponseDTO.from(q), "Chat message retrieved successfully"));
    }

    /**
     * GET /api/v1/chat/history/sessions/{sessionId}
     * Retrieves persisted chat_history rows for a given session ID.
     */
    @GetMapping("/history/sessions/{sessionId}")
    public ResponseEntity<ApiResponse<List<ChatHistory>>> getSessionHistory(@PathVariable String sessionId) {
        List<ChatHistory> entries = chatHistoryService != null
                ? chatHistoryService.loadForSession(sessionId)
                : List.of();
        return ResponseEntity.ok(ApiResponse.ok(entries, "Session chat history retrieved successfully"));
    }

    /**
     * DELETE /api/v1/chat/history/{id}
     * Deletes a single chat message by ID
     */
    @DeleteMapping("/history/{id}")
    public ResponseEntity<Void> deleteMessage(@PathVariable Long id){
        if (!questionService.exists(id)){
            throw new ResourceNotFoundException("Chat message",id);
        }
        questionService.deleteQuestion(id);
        return ResponseEntity.noContent().build();
    }
}
