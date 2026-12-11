package com.example.krishivaanibackend.service;

import org.springframework.stereotype.Service;

@Service
public class LanguageDetectionService {

    public String detect(String text, String requestedLanguage) {
        if (text != null) {
            if (text.codePoints().anyMatch(cp -> Character.UnicodeBlock.of(cp) == Character.UnicodeBlock.DEVANAGARI)) {
                return "hi";
            }
            if (text.codePoints().anyMatch(cp -> Character.UnicodeBlock.of(cp) == Character.UnicodeBlock.KANNADA)) {
                return "kn";
            }
        }
        if (requestedLanguage != null && !requestedLanguage.isBlank()) {
            String normalized = requestedLanguage.trim().toLowerCase();
            if (normalized.equals("hi") || normalized.equals("kn") || normalized.equals("en")) {
                return normalized;
            }
        }
        return "en";
    }

    public String instructionFor(String languageCode) {
        if (languageCode == null) {
            return "Please provide your complete answer in simple, clear English.";
        }
        return switch (languageCode.trim().toLowerCase()) {
            case "hi" -> "कृपया अपना संपूर्ण उत्तर केवल और केवल सरल, स्पष्ट हिंदी (देवनागरी लिपि) में दें।";
            case "kn" -> "ದಯವಿಟ್ಟು ನಿಮ್ಮ ಸಂಪೂರ್ಣ ಉತ್ತರವನ್ನು ಸರಳ ಕನ್ನಡದಲ್ಲಿ ನೀಡಿ.";
            default -> "Please provide your complete answer in simple, clear English.";
        };
    }
}
