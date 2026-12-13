package com.example.krishivaanibackend.service;

import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.filter.Filter;

import static org.assertj.core.api.Assertions.assertThat;

/** KV-049 / KV-072: language + crop tagging and the metadata filter built from them. */
class ChunkMetadataTaggerTest {

    @Test
    void detectLanguage_usesDominantScript() {
        assertThat(ChunkMetadataTagger.detectLanguage("Apply 2 kg/ha Atrazine 50% WP after sowing.")).isEqualTo("en");
        assertThat(ChunkMetadataTagger.detectLanguage("धान की रोपाई के बाद 2 किलो यूरिया डालें (Urea)")).isEqualTo("hi");
        assertThat(ChunkMetadataTagger.detectLanguage("ಬಿತ್ತನೆ ಮಾಡುವ ಮೊದಲು ಬೀಜೋಪಚಾರ ಮಾಡಿ (seed treatment)")).isEqualTo("kn");
    }

    @Test
    void detectLanguage_otherIndianScriptsAreNotTaggedEnglish() {
        assertThat(ChunkMetadataTagger.detectLanguage("நெல் சாகுபடி")).isEqualTo("ta");
        assertThat(ChunkMetadataTagger.detectLanguage("వరి సాగు")).isEqualTo("te");
        assertThat(ChunkMetadataTagger.detectLanguage("ধান চাষ")).isEqualTo("bn");
    }

    @Test
    void detectLanguage_blankOrNoLetters_defaultsToEnglish() {
        assertThat(ChunkMetadataTagger.detectLanguage(null)).isEqualTo("en");
        assertThat(ChunkMetadataTagger.detectLanguage("  ")).isEqualTo("en");
        assertThat(ChunkMetadataTagger.detectLanguage("12.5 / 60 x 45")).isEqualTo("en");
    }

    @Test
    void detectCrops_matchesSynonymsWithWordBoundaries() {
        assertThat(ChunkMetadataTagger.detectCrops("Transplant paddy seedlings; intercrop maize with red gram."))
                .containsExactly("Rice", "Maize", "Pigeonpea");
        // "corner" must not match corn, "scotton" must not match cotton
        assertThat(ChunkMetadataTagger.detectCrops("Stack bags in a corner of the scotton store.")).isEmpty();
        assertThat(ChunkMetadataTagger.detectCrops("Tomatoes and chillies under shade net")).containsExactly("Tomato", "Chilli");
    }

    @Test
    void detectCrops_hindiWholeWordsOnly() {
        assertThat(ChunkMetadataTagger.detectCrops("धान की रोपाई के बाद मक्का और अरहर की बुवाई करें।"))
                .containsExactly("Rice", "Maize", "Pigeonpea");
        // धान inside प्रधान ("chief") and तिल inside तिलहन ("oilseeds") are not crop words.
        assertThat(ChunkMetadataTagger.detectCrops("प्रधान वैज्ञानिक ने तिलहन फसलों पर सलाह दी")).isEmpty();
    }

    @Test
    void detectCrops_hindiNuktaSpellingsAreEquivalent() {
        String precomposed = "\u0909\u095C\u0926";        // उड़द with U+095C
        String decomposed = "\u0909\u0921\u093C\u0926";  // उड़द with ड + nukta
        assertThat(ChunkMetadataTagger.detectCrops(precomposed)).containsExactly("Black Gram");
        assertThat(ChunkMetadataTagger.detectCrops(decomposed)).containsExactly("Black Gram");
    }

    @Test
    void detectCrops_kannadaAllowsInflectionSuffixes() {
        assertThat(ChunkMetadataTagger.detectCrops("ಭತ್ತದ ಸಸಿಗಳನ್ನು ನಾಟಿ ಮಾಡಿ; ಮೆಕ್ಕೆಜೋಳವನ್ನು ಬಿತ್ತಿ"))
                .containsExactly("Rice", "Maize");
    }

    @Test
    void detectCrops_kannadaAmbiguousStemsDoNotMatchUnrelatedWords() {
        // ಕಬ್ಬಿಣ = iron, ಉದ್ದವಾದ = long, ಹತ್ತಿರ = near, ಮಾವ = uncle: none is a crop.
        assertThat(ChunkMetadataTagger.detectCrops("ಕಬ್ಬಿಣದ ಕೊರತೆ; ಉದ್ದವಾದ ಎಲೆ; ಹೊಲದ ಹತ್ತಿರ; ಮಾವ ಬಂದರು")).isEmpty();
        // ಕಡಲೆಕಾಯಿ is groundnut, ಕಡಲೆ is chickpea; ಕಬ್ಬಿನ (of sugarcane) is sugarcane.
        assertThat(ChunkMetadataTagger.detectCrops("ಕಡಲೆಕಾಯಿ ಹಿಂಡಿ")).containsExactly("Groundnut");
        assertThat(ChunkMetadataTagger.detectCrops("ಕಡಲೆ ಬಿತ್ತನೆ")).containsExactly("Chickpea");
        assertThat(ChunkMetadataTagger.detectCrops("ಕಬ್ಬಿನ ಬೆಳೆ")).containsExactly("Sugarcane");
    }

    @Test
    void normalizeCrops_acceptsHindiAndKannadaNames() {
        assertThat(ChunkMetadataTagger.normalizeCrops("धान, ರಾಗಿ")).containsExactly("Rice", "Finger Millet");
    }

    @Test
    void normalizeCrops_mapsSynonymsAndKeepsUnknownValues() {
        assertThat(ChunkMetadataTagger.normalizeCrops("paddy, Fodder (Bajra/Jowar); Dragon fruit"))
                .containsExactly("Rice", "Sorghum", "Pearl Millet", "Dragon fruit");
        assertThat(ChunkMetadataTagger.normalizeCrops("  ")).isEmpty();
    }

    @Test
    void normalizeLanguage_acceptsCodesAndNames() {
        assertThat(ChunkMetadataTagger.normalizeLanguage("Hindi")).isEqualTo("hi");
        assertThat(ChunkMetadataTagger.normalizeLanguage(" KN ")).isEqualTo("kn");
        assertThat(ChunkMetadataTagger.normalizeLanguage("fr")).isNull();
    }

    @Test
    void metadataFilter_buildsAndExpressionOfNormalisedValues() {
        Filter.Expression expr = MetadataFilter.of("Kannada", "paddy", "pest-control").toExpression();
        String rendered = expr.toString();
        assertThat(rendered).contains("language").contains("kn")
                .contains("crop").contains("Rice")
                .contains("category").contains("pest-control")
                .contains("AND");
    }

    @Test
    void metadataFilter_emptyAndWithoutLanguage() {
        assertThat(MetadataFilter.none().toExpression()).isNull();
        assertThat(MetadataFilter.of("hi", null, " ").toExpression()).isNotNull();
        assertThat(MetadataFilter.of("hi", null, null).withoutLanguage().toExpression()).isNull();
        assertThat(MetadataFilter.of("hi", "maize", null).withoutLanguage().toExpression().toString())
                .contains("Maize").doesNotContain("language");
    }
}
