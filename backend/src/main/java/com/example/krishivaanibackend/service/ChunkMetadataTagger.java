package com.example.krishivaanibackend.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * KV-049 / KV-072: derives the {@code language} and {@code crop} metadata written on every chunk.
 *
 * <p><b>Language</b> is decided by the dominant script of the chunk's letters
 * (Devanagari → {@code hi}, Kannada → {@code kn}, Latin → {@code en}, other Indian scripts → their
 * own codes). Text set in legacy (non-Unicode) Indic fonts extracts as Latin characters and is
 * therefore tagged {@code en}; such pages must be excluded or OCR'd before ingestion. Devanagari is also used by
 * Marathi, Konkani, Dogri etc., so callers that know the real language (e.g. the ingestion runner,
 * which maps the regional ICAR PDF page-by-page) should pass it explicitly instead of relying on
 * detection.
 *
 * <p><b>Crop</b> is detected from English, Hindi and Kannada vocabularies and mapped to one
 * canonical English name (so a crop filter matches chunks in every language):
 * <ul>
 *   <li>English: case-insensitive, with word boundaries.</li>
 *   <li>Hindi: whole words only (never substrings: धान must not match inside प्रधान).</li>
 *   <li>Kannada: a crop word followed by any case/postposition suffix (ಭತ್ತದ, ಮೆಕ್ಕೆಜೋಳವನ್ನು),
 *       because Kannada attaches them to the noun. Stems that would also start unrelated words
 *       are listed as explicit forms instead (ಕಬ್ಬು/ಕಬ್ಬಿನ, not ಕಬ್ಬ-, which starts ಕಬ್ಬಿಣ "iron";
 *       ಉದ್ದು/ಉದ್ದಿನ, not ಉದ್ದ "long"; ಮಾವು/ಮಾವಿನ, not ಮಾವ "uncle"), and ಕಡಲೆಕಾಯಿ is
 *       groundnut, not chickpea.</li>
 * </ul>
 * The Hindi/Kannada lists were checked against every match in the OCR text of the ICAR 2025
 * regional edition; they still need review by a native speaker. Ambiguous words with no safe
 * form are left out (e.g. Hindi आम, which also means "common"; Kannada ಜೋಳ, which is part of
 * "ಮೆಕ್ಕೆ ಜೋಳ" (maize) when written as two words; Kannada ಹೆಸರು, which also means "name").
 * Text is NFC-normalised before matching so nukta spellings (ड़ / ड़) compare equal.
 */
public final class ChunkMetadataTagger {

    /** Canonical crop name → English synonyms (lower-case regex fragments). */
    private static final Map<String, String> CROP_SYNONYMS = new LinkedHashMap<>();

    static {
        CROP_SYNONYMS.put("Rice", "rice|paddy");
        CROP_SYNONYMS.put("Wheat", "wheat");
        CROP_SYNONYMS.put("Maize", "maize|corn");
        CROP_SYNONYMS.put("Sorghum", "sorghum|jowar");
        CROP_SYNONYMS.put("Pearl Millet", "pearl\\s+millet|bajra");
        CROP_SYNONYMS.put("Finger Millet", "finger\\s+millet|ragi");
        CROP_SYNONYMS.put("Foxtail Millet", "foxtail\\s+millet");
        CROP_SYNONYMS.put("Groundnut", "groundnut|peanut");
        CROP_SYNONYMS.put("Soybean", "soybean|soyabean");
        CROP_SYNONYMS.put("Cotton", "cotton");
        CROP_SYNONYMS.put("Sugarcane", "sugarcane");
        CROP_SYNONYMS.put("Pigeonpea", "pigeon\\s*pea|red\\s+gram|arhar");
        CROP_SYNONYMS.put("Black Gram", "black\\s*gram|urdbean|urad");
        CROP_SYNONYMS.put("Green Gram", "green\\s*gram|mungbean|moong");
        CROP_SYNONYMS.put("Chickpea", "chickpea|bengal\\s+gram");
        CROP_SYNONYMS.put("Sesame", "sesame");
        CROP_SYNONYMS.put("Sunflower", "sunflower");
        CROP_SYNONYMS.put("Castor", "castor");
        CROP_SYNONYMS.put("Mustard", "mustard");
        CROP_SYNONYMS.put("Coconut", "coconut");
        CROP_SYNONYMS.put("Arecanut", "areca\\s*nut");
        CROP_SYNONYMS.put("Black Pepper", "black\\s+pepper");
        CROP_SYNONYMS.put("Coffee", "coffee");
        CROP_SYNONYMS.put("Banana", "banana");
        CROP_SYNONYMS.put("Mango", "mango");
        CROP_SYNONYMS.put("Citrus", "citrus");
        CROP_SYNONYMS.put("Tomato", "tomato(?:es)?");
        CROP_SYNONYMS.put("Brinjal", "brinjal|eggplant");
        CROP_SYNONYMS.put("Chilli", "chilli(?:es)?|chili");
        CROP_SYNONYMS.put("Onion", "onion");
        CROP_SYNONYMS.put("Potato", "potato(?:es)?");
        CROP_SYNONYMS.put("Pumpkin", "pumpkin");
        CROP_SYNONYMS.put("Okra", "okra|bhindi");
        CROP_SYNONYMS.put("Turmeric", "turmeric");
        CROP_SYNONYMS.put("Ginger", "ginger");
        CROP_SYNONYMS.put("Saffron", "saffron");
        CROP_SYNONYMS.put("Strawberry", "strawberr(?:y|ies)");
        CROP_SYNONYMS.put("Jute", "jute");
    }

    /** Canonical crop name → Hindi words (matched as whole words). */
    private static final Map<String, String> HINDI_SYNONYMS = new LinkedHashMap<>();

    static {
        HINDI_SYNONYMS.put("Rice", "धान|चावल");
        HINDI_SYNONYMS.put("Wheat", "गेहूं|गेहूँ");
        HINDI_SYNONYMS.put("Maize", "मक्का|मक्के");
        HINDI_SYNONYMS.put("Sorghum", "ज्वार");
        HINDI_SYNONYMS.put("Pearl Millet", "बाजरा|बाजरे");
        HINDI_SYNONYMS.put("Finger Millet", "रागी|मडुआ|मंडुआ");
        HINDI_SYNONYMS.put("Groundnut", "मूंगफली|मूँगफली");
        HINDI_SYNONYMS.put("Soybean", "सोयाबीन");
        HINDI_SYNONYMS.put("Cotton", "कपास");
        HINDI_SYNONYMS.put("Sugarcane", "गन्ना|गन्ने");
        HINDI_SYNONYMS.put("Pigeonpea", "अरहर|तुअर|तूर");
        HINDI_SYNONYMS.put("Black Gram", "उड़द|उर्द");
        HINDI_SYNONYMS.put("Green Gram", "मूंग|मूँग");
        HINDI_SYNONYMS.put("Chickpea", "चना|चने");
        HINDI_SYNONYMS.put("Sesame", "तिल");
        HINDI_SYNONYMS.put("Sunflower", "सूरजमुखी");
        HINDI_SYNONYMS.put("Castor", "अरंडी|अरण्डी");
        HINDI_SYNONYMS.put("Mustard", "सरसों");
        HINDI_SYNONYMS.put("Coconut", "नारियल");
        HINDI_SYNONYMS.put("Banana", "केला|केले");
        HINDI_SYNONYMS.put("Tomato", "टमाटर");
        HINDI_SYNONYMS.put("Brinjal", "बैंगन");
        HINDI_SYNONYMS.put("Chilli", "मिर्च|मिर्ची");
        HINDI_SYNONYMS.put("Onion", "प्याज");
        HINDI_SYNONYMS.put("Potato", "आलू");
        HINDI_SYNONYMS.put("Pumpkin", "कद्दू");
        HINDI_SYNONYMS.put("Okra", "भिंडी");
        HINDI_SYNONYMS.put("Turmeric", "हल्दी");
        HINDI_SYNONYMS.put("Ginger", "अदरक");
        HINDI_SYNONYMS.put("Jute", "जूट|पटसन");
    }

    /** Canonical crop name → Kannada word starts (any inflection suffix may follow). */
    private static final Map<String, String> KANNADA_SYNONYMS = new LinkedHashMap<>();

    static {
        KANNADA_SYNONYMS.put("Rice", "ಭತ್ತ");
        KANNADA_SYNONYMS.put("Wheat", "ಗೋಧಿ");
        KANNADA_SYNONYMS.put("Maize", "ಮೆಕ್ಕೆಜೋಳ|ಮೆಕ್ಕೆ ಜೋಳ|ಮುಸುಕಿನಜೋಳ|ಮುಸುಕಿನ ಜೋಳ");
        KANNADA_SYNONYMS.put("Pearl Millet", "ಸಜ್ಜೆ");
        KANNADA_SYNONYMS.put("Finger Millet", "ರಾಗಿ");
        KANNADA_SYNONYMS.put("Groundnut", "ನೆಲಗಡಲೆ|ಕಡಲೆಕಾಯಿ|ಶೇಂಗಾ|ಶೇಂಗ");
        KANNADA_SYNONYMS.put("Soybean", "ಸೋಯಾಬೀನ್|ಸೋಯಾ");
        KANNADA_SYNONYMS.put("Cotton", "ಹತ್ತಿ(?!ರ)");
        KANNADA_SYNONYMS.put("Sugarcane", "ಕಬ್ಬು|ಕಬ್ಬಿನ");
        KANNADA_SYNONYMS.put("Pigeonpea", "ತೊಗರಿ");
        KANNADA_SYNONYMS.put("Black Gram", "ಉದ್ದು|ಉದ್ದಿನ");
        KANNADA_SYNONYMS.put("Chickpea", "ಕಡಲೆ(?!ಕಾಯಿ)");
        KANNADA_SYNONYMS.put("Sunflower", "ಸೂರ್ಯಕಾಂತಿ");
        KANNADA_SYNONYMS.put("Coconut", "ತೆಂಗು|ತೆಂಗಿನ");
        KANNADA_SYNONYMS.put("Arecanut", "ಅಡಿಕೆ");
        KANNADA_SYNONYMS.put("Banana", "ಬಾಳೆ");
        KANNADA_SYNONYMS.put("Mango", "ಮಾವು|ಮಾವಿನ");
        KANNADA_SYNONYMS.put("Tomato", "ಟೊಮೆಟೊ|ಟೊಮ್ಯಾಟೊ|ಟೊಮೇಟೊ");
        KANNADA_SYNONYMS.put("Brinjal", "ಬದನೆ");
        KANNADA_SYNONYMS.put("Chilli", "ಮೆಣಸಿನಕಾಯಿ");
        KANNADA_SYNONYMS.put("Onion", "ಈರುಳ್ಳಿ");
        KANNADA_SYNONYMS.put("Potato", "ಆಲೂಗಡ್ಡೆ");
        KANNADA_SYNONYMS.put("Turmeric", "ಅರಿಶಿನ|ಅರಿಸಿನ");
        KANNADA_SYNONYMS.put("Ginger", "ಶುಂಠಿ");
    }

    /** Any letter or sign of an Indian script (Devanagari U+0900 … Malayalam U+0D7F). */
    private static final String INDIC = "[\\u0900-\\u0D7F]";

    /** Canonical crop name → patterns for all languages, in English-vocabulary order. */
    private static final Map<String, List<Pattern>> CROP_PATTERNS = new LinkedHashMap<>();

    static {
        CROP_SYNONYMS.forEach((canonical, synonyms) -> CROP_PATTERNS.computeIfAbsent(canonical, k -> new ArrayList<>())
                .add(Pattern.compile("\\b(?:" + synonyms + ")s?\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)));
        HINDI_SYNONYMS.forEach((canonical, words) -> CROP_PATTERNS.computeIfAbsent(canonical, k -> new ArrayList<>())
                .add(Pattern.compile("(?<!" + INDIC + ")(?:" + nfc(words) + ")(?!" + INDIC + ")")));
        KANNADA_SYNONYMS.forEach((canonical, stems) -> CROP_PATTERNS.computeIfAbsent(canonical, k -> new ArrayList<>())
                .add(Pattern.compile("(?<!" + INDIC + ")(?:" + nfc(stems) + ")")));
    }

    private static String nfc(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC);
    }

    private ChunkMetadataTagger() {}

    /** Unicode script block → language code used when that script dominates a chunk. */
    private static final Map<Character.UnicodeBlock, String> SCRIPT_LANGUAGE = new LinkedHashMap<>();

    static {
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.DEVANAGARI, "hi");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.KANNADA, "kn");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.BASIC_LATIN, "en");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.LATIN_1_SUPPLEMENT, "en");
        // Other Indian scripts present in the ICAR regional edition: tagged with their own codes so
        // they are never mistaken for English (they are outside the EN/HI/KN scope of the project).
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.TAMIL, "ta");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.TELUGU, "te");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.MALAYALAM, "ml");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.BENGALI, "bn");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.GUJARATI, "gu");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.GURMUKHI, "pa");
        SCRIPT_LANGUAGE.put(Character.UnicodeBlock.ORIYA, "or");
    }

    /**
     * Language code of the dominant script among the chunk's letters: {@code hi} (Devanagari),
     * {@code kn} (Kannada), {@code en} (Latin), or another Indian script's code (ta, te, ml, bn, gu,
     * pa, or). Returns {@code en} when the text has no letters, and {@code und} when the dominant
     * script is none of the above.
     */
    public static String detectLanguage(String text) {
        if (text == null || text.isBlank()) {
            return "en";
        }
        Map<String, Long> counts = new LinkedHashMap<>();
        long letters = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            if (!Character.isLetter(cp) && type != Character.NON_SPACING_MARK
                    && type != Character.COMBINING_SPACING_MARK) {
                continue;
            }
            letters++;
            String lang = SCRIPT_LANGUAGE.getOrDefault(Character.UnicodeBlock.of(cp), "und");
            counts.merge(lang, 1L, Long::sum);
        }
        if (letters == 0) {
            return "en";
        }
        // Highest count wins; ties resolve in SCRIPT_LANGUAGE order (hi, kn, en, ...).
        String best = null;
        long bestCount = -1;
        for (String lang : List.of("hi", "kn", "en", "ta", "te", "ml", "bn", "gu", "pa", "or", "und")) {
            long c = counts.getOrDefault(lang, 0L);
            if (c > bestCount) {
                best = lang;
                bestCount = c;
            }
        }
        return best;
    }

    /** Canonical crop names whose English, Hindi or Kannada names appear in the text, in vocabulary order. */
    public static List<String> detectCrops(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String normalized = nfc(text);
        List<String> crops = new ArrayList<>();
        CROP_PATTERNS.forEach((canonical, patterns) -> {
            if (patterns.stream().anyMatch(p -> p.matcher(normalized).find())) {
                crops.add(canonical);
            }
        });
        return crops;
    }

    /**
     * Normalises an uploader-supplied crop value ("paddy", "Rice", "maize, cotton") to canonical
     * names; unknown values are kept, trimmed, with their original spelling.
     */
    public static List<String> normalizeCrops(String cropParam) {
        if (cropParam == null || cropParam.isBlank()) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String raw : cropParam.split("[,;|]")) {
            String value = raw.trim();
            if (value.isEmpty()) {
                continue;
            }
            List<String> detected = detectCrops(value);
            if (!detected.isEmpty()) {
                out.addAll(detected);
            } else {
                out.add(value);
            }
        }
        return List.copyOf(out);
    }

    /** Normalises a language code to {@code en}/{@code hi}/{@code kn}, or {@code null} if unknown/blank. */
    public static String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            return null;
        }
        String value = language.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "en", "english" -> "en";
            case "hi", "hindi" -> "hi";
            case "kn", "kannada" -> "kn";
            default -> null;
        };
    }
}
