package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.exception.TtsUnavailableException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
}
