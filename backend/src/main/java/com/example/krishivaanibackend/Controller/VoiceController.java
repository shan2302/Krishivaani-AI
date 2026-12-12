package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.dto.ApiResponse;
import com.example.krishivaanibackend.dto.TtsRequestDTO;
import com.example.krishivaanibackend.dto.VoiceQueryResponseDTO;
import com.example.krishivaanibackend.dto.VoiceTranscribeRequestDTO;
import com.example.krishivaanibackend.entity.Question;
import com.example.krishivaanibackend.service.ChatHistoryService;
import com.example.krishivaanibackend.service.LanguageDetectionService;
import com.example.krishivaanibackend.service.QuestionService;
import com.example.krishivaanibackend.service.RagService;
import com.example.krishivaanibackend.service.SpeechService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Base64;

@RestController
@RequestMapping("/api/v1/voice")
public class VoiceController {

    private static final Logger log = LoggerFactory.getLogger(VoiceController.class);

    private final SpeechService speechService;
    private final RagService ragService;
    private final QuestionService questionService;
    private final ChatHistoryService chatHistoryService;
    private final LanguageDetectionService languageDetectionService;

    public VoiceController(SpeechService speechService) {
        this(speechService, null, null, null, new LanguageDetectionService());
    }

    @Autowired
    public VoiceController(
            SpeechService speechService,
            RagService ragService,
            QuestionService questionService,
            ChatHistoryService chatHistoryService,
            LanguageDetectionService languageDetectionService
    ) {
        this.speechService = speechService;
        this.ragService = ragService;
        this.questionService = questionService;
        this.chatHistoryService = chatHistoryService;
        this.languageDetectionService = languageDetectionService != null
                ? languageDetectionService
                : new LanguageDetectionService();
    }

    @PostMapping("/transcribe")
    public ResponseEntity<VoiceTranscribeRequestDTO> transcribe(
            @RequestParam("audio") MultipartFile audioFile,
            @RequestParam(value = "language", defaultValue = "auto") String language
    ) {
        if (audioFile.isEmpty()) {
            throw new IllegalArgumentException("Empty file");
        }
        String transcription = speechService.transcribe(audioFile, language);
        String explicitHint = "auto".equalsIgnoreCase(language) ? null : language;
        String resolvedLang = languageDetectionService.detect(transcription, explicitHint);
        return ResponseEntity.ok(new VoiceTranscribeRequestDTO(transcription, resolvedLang));
    }

    @PostMapping("/tts")
    public ResponseEntity<byte[]> synthesizeSpeech(@Valid @RequestBody TtsRequestDTO request) {
        SpeechService.TtsAudio audio = speechService.synthesize(request.getText(), request.getLanguage());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(audio.contentType()));
        headers.set("X-TTS-Engine", audio.engine());
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"krishivaani-tts.wav\"");
        return new ResponseEntity<>(audio.audioBytes(), headers, HttpStatus.OK);
    }

    /**
     * KV-118: End-to-end voice -> Whisper STT -> RAG retrieval & generation -> TTS pipeline.
     */
    @PostMapping("/query")
    public ResponseEntity<ApiResponse<VoiceQueryResponseDTO>> voiceQuery(
            @RequestParam("audio") MultipartFile audioFile,
            @RequestParam(value = "language", defaultValue = "auto") String language,
            @RequestParam(value = "sessionId", required = false) String sessionId,
            @RequestParam(value = "includeAudio", defaultValue = "true") boolean includeAudio,
            Authentication authentication
    ) {
        if (audioFile.isEmpty()) {
            throw new IllegalArgumentException("Empty audio file");
        }
        if (ragService == null || questionService == null) {
            throw new IllegalStateException("RAG pipeline is not configured for voice queries.");
        }

        String transcription = speechService.transcribe(audioFile, language);
        if (transcription == null || transcription.isBlank()) {
            throw new IllegalArgumentException("No speech could be transcribed from the audio file.");
        }

        String explicitHint = "auto".equalsIgnoreCase(language) ? null : language;
        String resolvedLang = languageDetectionService.detect(transcription, explicitHint);

        RagService.RagAnswerResult ragResult = ragService.answerWithCitations(transcription, resolvedLang);

        Question saved = questionService.submitQuestion(transcription, resolvedLang);
        Question updated = questionService.updateAnswer(saved.getId(), ragResult.answer());

        if (chatHistoryService != null) {
            String userEmail = authentication != null ? authentication.getName() : null;
            chatHistoryService.saveEntry(userEmail, sessionId, transcription, ragResult.answer(), resolvedLang);
        }

        VoiceQueryResponseDTO dto = new VoiceQueryResponseDTO();
        dto.setQuestionId(updated.getId());
        dto.setTranscription(transcription);
        dto.setLanguage(resolvedLang);
        dto.setAnswer(ragResult.answer());
        dto.setSources(ragResult.sources());

        if (includeAudio) {
            try {
                SpeechService.TtsAudio audio = speechService.synthesize(ragResult.answer(), resolvedLang);
                dto.setAudioBase64(Base64.getEncoder().encodeToString(audio.audioBytes()));
                dto.setAudioContentType(audio.contentType());
                dto.setTtsEngine(audio.engine());
                dto.setTtsStatus("GENERATED");
            } catch (RuntimeException ex) {
                log.warn("Voice query TTS synthesis skipped: {}", ex.getMessage());
                dto.setTtsStatus("UNAVAILABLE");
            }
        } else {
            dto.setTtsStatus("SKIPPED");
        }

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(dto, "Voice query processed successfully"));
    }
}
