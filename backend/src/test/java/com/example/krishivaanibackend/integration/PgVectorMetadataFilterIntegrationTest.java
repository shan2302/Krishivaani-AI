package com.example.krishivaanibackend.integration;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.service.DocumentIngestionPipeline;
import com.example.krishivaanibackend.service.MetadataFilter;
import com.example.krishivaanibackend.service.RagService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * KV-052 / KV-053 / KV-072 against a <b>real PostgreSQL + pgvector</b> database.
 *
 * <p>Runs the real {@link DocumentIngestionPipeline} and {@link RagService#retrieve} over a real
 * {@link PgVectorStore} (HNSW, cosine). Embeddings come from {@link HashingEmbeddingModel}, a
 * deterministic bag-of-words embedder, so no API key is needed: this verifies the SQL/jsonpath
 * metadata filters, list-valued {@code crop} matching and cosine ranking. It says nothing about the
 * retrieval quality of the production Gemini embeddings.
 *
 * <p>Opt-in; uses its own table ({@code kv_it_filter_vectors}), dropped afterwards:
 * <pre>
 * sh mvnw test -Dtest=PgVectorMetadataFilterIntegrationTest \
 *   -Dkv.pgvector.url=jdbc:postgresql://localhost:5432/krishivaani \
 *   -Dkv.pgvector.user=postgres -Dkv.pgvector.password=postgres
 * </pre>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PgVectorMetadataFilterIntegrationTest {

    private static final String TABLE = "kv_it_filter_vectors";
    private static final int DIMS = 256;

    /**
     * Shares at least one word with every stored chunk. With the hashing embedder a chunk that
     * shares no word with the query is exactly orthogonal (cosine distance 1) and Spring AI's
     * {@code distance < 1 - threshold} excludes it even at threshold 0, so filter tests use this
     * query to make the metadata filter the only thing deciding which chunks come back.
     */
    private static final String MATCHES_ALL = "tricyclazole armyworm gypsum इमामेक्टिन ಸಿಂಪಡಿಸಿ";

    private JdbcTemplate jdbc;
    private RagService ragService;

    @BeforeAll
    void setUp() throws Exception {
        String url = System.getProperty("kv.pgvector.url");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "set -Dkv.pgvector.url to run against pgvector");

        DriverManagerDataSource ds = new DriverManagerDataSource(url,
                System.getProperty("kv.pgvector.user", "postgres"), System.getProperty("kv.pgvector.password", ""));
        jdbc = new JdbcTemplate(ds);

        PgVectorStore store = PgVectorStore.builder(jdbc, new HashingEmbeddingModel())
                .vectorTableName(TABLE)
                .dimensions(DIMS)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .initializeSchema(true)
                .removeExistingVectorStoreTable(true)
                .build();
        store.afterPropertiesSet();

        DocumentIngestionPipeline pipeline = new DocumentIngestionPipeline(store, 500, 200, 5, 5000, 0);

        AgriculturalDocument english = new AgriculturalDocument("EN advisory", "n/a", "pest-control", "ICAR");
        pipeline.chunkAndStore(List.of(
                new Document("Paddy blast is controlled by tricyclazole spray at tillering stage.", Map.of("page", 1)),
                new Document("Maize fall armyworm: apply emamectin benzoate into the whorl. Intercrop maize with pigeon pea.",
                        Map.of("page", 2))
        ), english, null);

        AgriculturalDocument nutrient = new AgriculturalDocument("EN nutrients", "n/a", "nutrient-management", "ICAR");
        pipeline.chunkAndStore(List.of(
                new Document("Groundnut needs gypsum at flowering for pod filling.", Map.of("page", 5))
        ), nutrient, null);

        AgriculturalDocument hindi = new AgriculturalDocument("HI advisory", "n/a", "pest-control", "ICAR");
        pipeline.chunkAndStore(List.of(
                new Document("मक्का में फॉल आर्मीवर्म के नियंत्रण के लिए इमामेक्टिन बेंजोएट का छिड़काव करें।", Map.of("page", 9))
        ), hindi, null, new DocumentIngestionPipeline.ChunkTags(null, "maize"));

        AgriculturalDocument kannada = new AgriculturalDocument("KN advisory", "n/a", "pest-control", "UAS");
        pipeline.chunkAndStore(List.of(
                new Document("ಭತ್ತದ ಬೆಂಕಿ ರೋಗ ನಿಯಂತ್ರಣಕ್ಕೆ ಟ್ರೈಸೈಕ್ಲಜೋಲ್ ಸಿಂಪಡಿಸಿ.", Map.of("page", 3))
        ), kannada, null, new DocumentIngestionPipeline.ChunkTags("kn", "paddy"));

        ragService = new RagService(store, mock(ChatClient.class));
    }

    @AfterAll
    void tearDown() {
        if (jdbc != null) {
            jdbc.execute("DROP TABLE IF EXISTS public." + TABLE);
        }
    }

    private List<String> titles(List<Document> docs) {
        return docs.stream().map(d -> String.valueOf(d.getMetadata().get("title"))).toList();
    }

    @Test
    void storedRowsCarryLanguageCropAndPageInJsonMetadata() {
        Long rows = jdbc.queryForObject("SELECT count(*) FROM public." + TABLE, Long.class);
        Long hindi = jdbc.queryForObject(
                "SELECT count(*) FROM public." + TABLE + " WHERE metadata->>'language' = 'hi'", Long.class);
        Long withPage = jdbc.queryForObject(
                "SELECT count(*) FROM public." + TABLE + " WHERE metadata->>'page' IS NOT NULL", Long.class);
        String maizeCrops = jdbc.queryForObject(
                "SELECT metadata->>'crop' FROM public." + TABLE + " WHERE metadata->>'page' = '2'", String.class);
        String index = jdbc.queryForObject(
                "SELECT indexdef FROM pg_indexes WHERE tablename = '" + TABLE + "' AND indexdef ILIKE '%hnsw%'", String.class);

        assertThat(rows).isEqualTo(5);
        assertThat(hindi).isEqualTo(1);
        assertThat(withPage).isEqualTo(5);
        assertThat(maizeCrops).contains("Maize").contains("Pigeonpea");
        assertThat(index).contains("vector_cosine_ops");
    }

    @Test
    void cosineRanking_putsTheChunkSharingMostWordsFirst() {
        // page 2 shares "maize", "fall", "armyworm"; page 1 shares only "tricyclazole"
        List<Document> docs = ragService.retrieve("maize fall armyworm tricyclazole",
                MetadataFilter.none(), 3, 0.0, false);
        assertThat(docs).hasSizeGreaterThanOrEqualTo(2);
        assertThat(docs.get(0).getText()).contains("fall armyworm");
        assertThat(docs.get(1).getText()).contains("tricyclazole");
        assertThat(docs.get(0).getScore()).isGreaterThan(docs.get(1).getScore());
    }

    @Test
    void cropFilter_matchesElementsOfListValuedCropMetadata() {
        List<Document> docs = ragService.retrieve(MATCHES_ALL, MetadataFilter.of(null, "Maize", null), 10, 0.0, false);
        // EN page 2 has crop [Maize, Pigeonpea]; the HI chunk got Maize from the explicit tag
        assertThat(titles(docs)).containsExactlyInAnyOrder("EN advisory", "HI advisory");

        docs = ragService.retrieve(MATCHES_ALL, MetadataFilter.of(null, "pigeon pea", null), 10, 0.0, false);
        assertThat(docs).hasSize(1);
        assertThat(docs.get(0).getText()).contains("pigeon pea");
    }

    @Test
    void languageFilter_returnsOnlyThatLanguage() {
        List<Document> hi = ragService.retrieve(MATCHES_ALL, MetadataFilter.of("hi", null, null), 10, 0.0, false);
        assertThat(titles(hi)).containsExactly("HI advisory");

        List<Document> en = ragService.retrieve(MATCHES_ALL, MetadataFilter.of("en", null, null), 10, 0.0, false);
        assertThat(en).hasSize(3).allSatisfy(d -> assertThat(d.getMetadata()).containsEntry("language", "en"));
    }

    @Test
    void combinedCropAndCategory_areAndedTogether() {
        List<Document> docs = ragService.retrieve(MATCHES_ALL, MetadataFilter.of(null, "paddy", "pest-control"), 10, 0.0, false);
        assertThat(titles(docs)).containsExactlyInAnyOrder("EN advisory", "KN advisory");
        assertThat(docs).allSatisfy(d -> assertThat(d.getText()).doesNotContain("armyworm"));

        assertThat(ragService.retrieve(MATCHES_ALL, MetadataFilter.of(null, "groundnut", "pest-control"), 10, 0.0, false))
                .isEmpty();
    }

    @Test
    void languageFallback_keepsCropRestriction() {
        // No Kannada maize chunk exists: the fallback drops language but must still require Maize
        List<Document> docs = ragService.retrieve(MATCHES_ALL, MetadataFilter.of("kn", "maize", null), 10, 0.0, true);
        assertThat(titles(docs)).containsExactlyInAnyOrder("EN advisory", "HI advisory");
    }

    /** Deterministic bag-of-words embedder: each word is hashed into one of DIMS buckets, then L2-normalised. */
    static class HashingEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> out = new ArrayList<>();
            List<String> texts = request.getInstructions();
            for (int i = 0; i < texts.size(); i++) {
                out.add(new Embedding(vector(texts.get(i)), i));
            }
            return new EmbeddingResponse(out);
        }

        @Override
        public float[] embed(Document document) {
            return vector(document.getText());
        }

        @Override
        public int dimensions() {
            return DIMS;
        }

        static float[] vector(String text) {
            float[] v = new float[DIMS];
            for (String token : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{M}\\p{N}]+")) {
                if (!token.isBlank()) {
                    v[Math.floorMod(token.hashCode(), DIMS)] += 1f;
                }
            }
            double norm = 0;
            for (float x : v) norm += x * x;
            norm = Math.sqrt(norm);
            if (norm > 0) {
                for (int i = 0; i < DIMS; i++) v[i] = (float) (v[i] / norm);
            }
            return v;
        }
    }
}
