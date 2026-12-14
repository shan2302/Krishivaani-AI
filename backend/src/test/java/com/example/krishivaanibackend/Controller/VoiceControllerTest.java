package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.dto.TtsRequestDTO;
import com.example.krishivaanibackend.entity.Question;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.exception.TtsUnavailableException;
import com.example.krishivaanibackend.service.ChatHistoryService;
import com.example.krishivaanibackend.service.JwtService;
import com.example.krishivaanibackend.service.LanguageDetectionService;
import com.example.krishivaanibackend.service.QuestionService;
import com.example.krishivaanibackend.service.RagService;
import com.example.krishivaanibackend.service.SpeechService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(VoiceController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class VoiceControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private SpeechService speechService;
    @MockitoBean private RagService ragService;
    @MockitoBean private QuestionService questionService;
    @MockitoBean private ChatHistoryService chatHistoryService;
    @MockitoBean private LanguageDetectionService languageDetectionService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void transcribe_validAudio_returnsTranscription() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "query.wav", "audio/wav", "RIFFDATA".getBytes());
        when(speechService.transcribe(any(), eq("hi"))).thenReturn("गेहूं की सिंचाई कब करें?");
        when(languageDetectionService.detect("गेहूं की सिंचाई कब करें?", "hi")).thenReturn("hi");

        mockMvc.perform(multipart("/api/v1/voice/transcribe").file(audio).param("language", "hi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transcription").value("गेहूं की सिंचाई कब करें?"))
                .andExpect(jsonPath("$.language").value("hi"))
                .andExpect(jsonPath("$.status").value("Success"));
    }

    @Test
    void transcribe_englishAutoDetect_returnsEnglishTranscription() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "query_en.wav", "audio/wav", "RIFFDATA".getBytes());
        when(speechService.transcribe(any(), eq("auto"))).thenReturn("How to control wheat rust?");
        when(languageDetectionService.detect("How to control wheat rust?", null)).thenReturn("en");

        mockMvc.perform(multipart("/api/v1/voice/transcribe").file(audio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transcription").value("How to control wheat rust?"))
                .andExpect(jsonPath("$.language").value("en"))
                .andExpect(jsonPath("$.status").value("Success"));
    }

    @Test
    void transcribe_emptyAudio_returns400() throws Exception {
        MockMultipartFile empty = new MockMultipartFile("audio", "empty.wav", "audio/wav", new byte[0]);

        mockMvc.perform(multipart("/api/v1/voice/transcribe").file(empty).param("language", "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void synthesizeSpeech_validRequest_returnsAudioWav() throws Exception {
        byte[] fakeWav = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'A', 'V', 'E'};
        when(speechService.synthesize("Apply Propiconazole 25 EC.", "en"))
                .thenReturn(new SpeechService.TtsAudio(fakeWav, "audio/wav", "espeak-ng"));

        TtsRequestDTO req = new TtsRequestDTO("Apply Propiconazole 25 EC.", "en");

        mockMvc.perform(post("/api/v1/voice/tts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "audio/wav"))
                .andExpect(header().string("X-TTS-Engine", "espeak-ng"))
                .andExpect(content().bytes(fakeWav));
    }

    @Test
    void synthesizeSpeech_blankText_returns400() throws Exception {
        TtsRequestDTO req = new TtsRequestDTO("   ", "en");

        mockMvc.perform(post("/api/v1/voice/tts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void synthesizeSpeech_whenTtsEngineMissing_returns503() throws Exception {
        when(speechService.synthesize("Hello farmer", "en"))
                .thenThrow(new TtsUnavailableException("No TTS engine installed"));

        TtsRequestDTO req = new TtsRequestDTO("Hello farmer", "en");

        mockMvc.perform(post("/api/v1/voice/tts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void voiceQuery_endToEndPipeline_returnsTranscriptionAnswerCitationsAndAudio() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "farmer.webm", "audio/webm", "AUDIO".getBytes());
        when(speechService.transcribe(any(), eq("en"))).thenReturn("How to treat wheat rust?");
        when(languageDetectionService.detect("How to treat wheat rust?", "en")).thenReturn("en");

        SourceCitationDTO citation = new SourceCitationDTO();
        citation.setTitle("Wheat Rust Control");
        citation.setSource("ICAR");

        when(ragService.answerWithCitations("How to treat wheat rust?", "en"))
                .thenReturn(new RagService.RagAnswerResult("Spray Propiconazole 25 EC at 1 ml/litre.", List.of(citation)));

        Question q = new Question("How to treat wheat rust?", "en");
        q.setAnswer("Spray Propiconazole 25 EC at 1 ml/litre.");
        when(questionService.submitQuestion("How to treat wheat rust?", "en")).thenReturn(q);
        when(questionService.updateAnswer(any(), eq("Spray Propiconazole 25 EC at 1 ml/litre."))).thenReturn(q);

        byte[] wav = new byte[]{'R', 'I', 'F', 'F', 1, 2, 3, 4};
        when(speechService.synthesize("Spray Propiconazole 25 EC at 1 ml/litre.", "en"))
                .thenReturn(new SpeechService.TtsAudio(wav, "audio/wav", "piper"));

        mockMvc.perform(multipart("/api/v1/voice/query")
                        .file(audio)
                        .param("language", "en")
                        .param("sessionId", "voice-sess-1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.transcription").value("How to treat wheat rust?"))
                .andExpect(jsonPath("$.data.language").value("en"))
                .andExpect(jsonPath("$.data.answer").value("Spray Propiconazole 25 EC at 1 ml/litre."))
                .andExpect(jsonPath("$.data.sources[0].title").value("Wheat Rust Control"))
                .andExpect(jsonPath("$.data.ttsStatus").value("GENERATED"))
                .andExpect(jsonPath("$.data.ttsEngine").value("piper"))
                .andExpect(jsonPath("$.data.audioBase64").isNotEmpty());
    }

    @Test
    void voiceQuery_whenTtsUnavailable_stillReturnsGroundedAnswer() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "farmer.webm", "audio/webm", "AUDIO".getBytes());
        when(speechService.transcribe(any(), eq("en"))).thenReturn("Cotton irrigation?");
        when(languageDetectionService.detect("Cotton irrigation?", "en")).thenReturn("en");
        when(ragService.answerWithCitations("Cotton irrigation?", "en"))
                .thenReturn(new RagService.RagAnswerResult("Irrigate at 0.8 ETc.", List.of()));

        Question q = new Question("Cotton irrigation?", "en");
        q.setAnswer("Irrigate at 0.8 ETc.");
        when(questionService.submitQuestion("Cotton irrigation?", "en")).thenReturn(q);
        when(questionService.updateAnswer(any(), eq("Irrigate at 0.8 ETc."))).thenReturn(q);
        when(speechService.synthesize("Irrigate at 0.8 ETc.", "en"))
                .thenThrow(new TtsUnavailableException("Unavailable"));

        mockMvc.perform(multipart("/api/v1/voice/query").file(audio).param("language", "en"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.answer").value("Irrigate at 0.8 ETc."))
                .andExpect(jsonPath("$.data.ttsStatus").value("UNAVAILABLE"));
    }

    @Test
    void transcribe_kannadaAudio_returnsKannadaTranscription() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "query_kn.wav", "audio/wav", "RIFFDATA".getBytes());
        when(speechService.transcribe(any(), eq("kn"))).thenReturn("ಭತ್ತದ ಬೆಳೆಗೆ ಯಾವ ಗೊಬ್ಬರ ಬೇಕು?");
        when(languageDetectionService.detect("ಭತ್ತದ ಬೆಳೆಗೆ ಯಾವ ಗೊಬ್ಬರ ಬೇಕು?", "kn")).thenReturn("kn");

        mockMvc.perform(multipart("/api/v1/voice/transcribe").file(audio).param("language", "kn"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transcription").value("ಭತ್ತದ ಬೆಳೆಗೆ ಯಾವ ಗೊಬ್ಬರ ಬೇಕು?"))
                .andExpect(jsonPath("$.language").value("kn"));
    }

    @Test
    void synthesizeSpeech_hindiRequest_returnsPiperAudioWav() throws Exception {
        byte[] fakeWav = new byte[]{'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'A', 'V', 'E'};
        when(speechService.synthesize("धान में ब्लास्ट रोग नियंत्रण के लिए ट्राइसाइक्लाज़ोल का छिड़काव करें।", "hi"))
                .thenReturn(new SpeechService.TtsAudio(fakeWav, "audio/wav", "piper"));

        TtsRequestDTO req = new TtsRequestDTO("धान में ब्लास्ट रोग नियंत्रण के लिए ट्राइसाइक्लाज़ोल का छिड़काव करें।", "hi");

        mockMvc.perform(post("/api/v1/voice/tts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "audio/wav"))
                .andExpect(header().string("X-TTS-Engine", "piper"))
                .andExpect(content().bytes(fakeWav));
    }

    @Test
    void voiceQuery_hindiEndToEnd_returnsHindiAnswerAndTtsAudio() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "farmer_hi.webm", "audio/webm", "AUDIO".getBytes());
        when(speechService.transcribe(any(), eq("hi"))).thenReturn("धान के ब्लास्ट रोग का उपचार क्या है?");
        when(languageDetectionService.detect("धान के ब्लास्ट रोग का उपचार क्या है?", "hi")).thenReturn("hi");

        SourceCitationDTO citation = new SourceCitationDTO();
        citation.setTitle("ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi");
        citation.setSource("ICAR");

        when(ragService.answerWithCitations("धान के ब्लास्ट रोग का उपचार क्या है?", "hi"))
                .thenReturn(new RagService.RagAnswerResult("ट्राइसाइक्लाज़ोल 75 WP 0.6 ग्राम/लीटर पानी में छिड़कें।", List.of(citation)));

        Question q = new Question("धान के ब्लास्ट रोग का उपचार क्या है?", "hi");
        q.setAnswer("ट्राइसाइक्लाज़ोल 75 WP 0.6 ग्राम/लीटर पानी में छिड़कें।");
        when(questionService.submitQuestion("धान के ब्लास्ट रोग का उपचार क्या है?", "hi")).thenReturn(q);
        when(questionService.updateAnswer(any(), eq("ट्राइसाइक्लाज़ोल 75 WP 0.6 ग्राम/लीटर पानी में छिड़कें।"))).thenReturn(q);

        byte[] wav = new byte[]{'R', 'I', 'F', 'F', 5, 6, 7, 8};
        when(speechService.synthesize("ट्राइसाइक्लाज़ोल 75 WP 0.6 ग्राम/लीटर पानी में छिड़कें।", "hi"))
                .thenReturn(new SpeechService.TtsAudio(wav, "audio/wav", "piper"));

        mockMvc.perform(multipart("/api/v1/voice/query")
                        .file(audio)
                        .param("language", "hi")
                        .param("sessionId", "voice-hi-1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.language").value("hi"))
                .andExpect(jsonPath("$.data.ttsStatus").value("GENERATED"))
                .andExpect(jsonPath("$.data.ttsEngine").value("piper"))
                .andExpect(jsonPath("$.data.sources[0].title").value("ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi"));
    }
}
