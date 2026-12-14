package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.exception.TtsUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SpeechServiceTest {

    @Test
    void stripMarkdownForSpeech_removesHeadingsBoldAndBullets() {
        String raw = "## Wheat Rust\n• Spray **Propiconazole 25 EC** at 1 ml/litre.\n* Repeat after 15 days.";
        String cleaned = SpeechService.stripMarkdownForSpeech(raw);
        assertThat(cleaned).isEqualTo("Wheat Rust Spray Propiconazole 25 EC at 1 ml/litre. Repeat after 15 days.");
    }

    @Test
    void synthesize_blankText_throwsIllegalArgumentException() {
        SpeechService service = new SpeechService("test-key");
        assertThatThrownBy(() -> service.synthesize("   ", "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be blank");
    }

    @Test
    void synthesize_unconfiguredPiperProvider_throwsTtsUnavailableException() {
        SpeechService service = new SpeechService(
                "test-key", "piper", "piper", "", "espeak-ng", "", "", "tts-1", "alloy"
        );
        assertThatThrownBy(() -> service.synthesize("Water cotton crops regularly.", "en"))
                .isInstanceOf(TtsUnavailableException.class);
    }

    @Test
    void synthesize_unconfiguredOpenAiCompatibleProvider_throwsTtsUnavailableException() {
        SpeechService service = new SpeechService(
                "test-key", "openai-compatible", "piper", "", "espeak-ng", "", "", "tts-1", "alloy"
        );
        assertThatThrownBy(() -> service.synthesize("Water cotton crops regularly.", "en"))
                .isInstanceOf(TtsUnavailableException.class);
    }

    @Test
    void resolvePiperModel_selectsLanguageSpecificModelAndFallsBackToDefault() {
        SpeechService service = new SpeechService(
                "test-key", "piper", "piper", "default.onnx",
                "en_US.onnx", "hi_IN.onnx", "kn_IN.onnx", false,
                "espeak-ng", "", "", "tts-1", "alloy",
                RestClient.builder()
        );
        assertThat(service.resolvePiperModel("en")).isEqualTo("en_US.onnx");
        assertThat(service.resolvePiperModel("hi")).isEqualTo("hi_IN.onnx");
        assertThat(service.resolvePiperModel("kn")).isEqualTo("kn_IN.onnx");
        assertThat(service.resolvePiperModel("fr")).isEqualTo("en_US.onnx");
    }

    @Test
    void transcribe_hindiAndKannada_sendsLanguageHintToWhisperEndpoint() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.groq.com/openai/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("https://api.groq.com/openai/v1/audio/transcriptions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-groq-key"))
                .andExpect(content().string(containsString("whisper-large-v3-turbo")))
                .andExpect(content().string(containsString("hi")))
                .andRespond(withSuccess("{\"text\": \"धान की फसल में यूरिया कब डालें?\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api.groq.com/openai/v1/audio/transcriptions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("kn")))
                .andRespond(withSuccess("{\"text\": \"ಭತ್ತದ ಬೆಳೆಗೆ ನೀರಾವರಿ ಹೇಗೆ ಮಾಡಬೇಕು?\"}", MediaType.APPLICATION_JSON));

        SpeechService service = new SpeechService(
                "test-groq-key", "auto", "piper", "", "", "", "", false,
                "espeak-ng", "", "", "tts-1", "alloy", builder
        );

        MockMultipartFile hiAudio = new MockMultipartFile("audio", "hi.wav", "audio/wav", "RIFF".getBytes());
        MockMultipartFile knAudio = new MockMultipartFile("audio", "kn.wav", "audio/wav", "RIFF".getBytes());

        assertThat(service.transcribe(hiAudio, "hi")).isEqualTo("धान की फसल में यूरिया कब डालें?");
        assertThat(service.transcribe(knAudio, "kn")).isEqualTo("ಭತ್ತದ ಬೆಳೆಗೆ ನೀರಾವರಿ ಹೇಗೆ ಮಾಡಬೇಕು?");
        server.verify();
    }
}
