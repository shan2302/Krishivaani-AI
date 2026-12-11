package com.example.krishivaanibackend.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LanguageDetectionServiceTest {

    private final LanguageDetectionService service = new LanguageDetectionService();

    @Test
    void detect_identifiesDevanagariAndKannadaOverRequestedLanguage() {
        assertThat(service.detect("गेहूं की खेती कैसे करें?", "en")).isEqualTo("hi");
        assertThat(service.detect("ಗೋಧಿ ಬೆಳೆಗೆ ಗೊಬ್ಬರ ಎಷ್ಟು?", "en")).isEqualTo("kn");
    }

    @Test
    void detect_fallsBackToRequestedOrDefaultEnglish() {
        assertThat(service.detect("How to irrigate cotton?", "hi")).isEqualTo("hi");
        assertThat(service.detect("How to irrigate cotton?", "KN")).isEqualTo("kn");
        assertThat(service.detect("How to irrigate cotton?", "fr")).isEqualTo("en");
        assertThat(service.detect(null, null)).isEqualTo("en");
    }

    @Test
    void instructionFor_returnsLocalizedInstruction() {
        assertThat(service.instructionFor("hi")).contains("हिंदी");
        assertThat(service.instructionFor("kn")).contains("ಕನ್ನಡ");
        assertThat(service.instructionFor("en")).contains("English");
        assertThat(service.instructionFor(null)).contains("English");
    }
}
