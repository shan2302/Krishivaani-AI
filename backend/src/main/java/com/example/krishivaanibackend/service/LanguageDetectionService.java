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
            case "hi" -> "कृपया अपना संपूर्ण उत्तर केवल और केवल सरल, स्पष्ट हिंदी (देवनागरी लिपि) में दें। केवल दिए गए कृषि संदर्भ के आधार पर ही उत्तर दें; यदि जानकारी अपर्याप्त हो तो स्पष्ट रूप से बताएं और अनुमान न लगाएं।";
            case "kn" -> "ದಯವಿಟ್ಟು ನಿಮ್ಮ ಸಂಪೂರ್ಣ ಉತ್ತರವನ್ನು ಸರಳ ಕನ್ನಡದಲ್ಲಿ ನೀಡಿ. ನೀಡಿರುವ ಕೃಷಿ ಮಾಹಿತಿಯ ಆಧಾರದ ಮೇಲೆ ಮಾತ್ರ ಉತ್ತರಿಸಿ; ಮಾಹಿತಿ ಅಪೂರ್ಣವಾಗಿದ್ದರೆ ಸ್ಪಷ್ಟವಾಗಿ ತಿಳಿಸಿ ಮತ್ತು ಊಹಿಸಿ ಉತ್ತರಿಸಬೇಡಿ.";
            default -> "Please provide your complete answer in simple, clear English. Answer strictly from the provided agricultural context; if the evidence is insufficient, clearly state what is missing without guessing.";
        };
    }
}
