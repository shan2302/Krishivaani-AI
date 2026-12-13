package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.SourceCitationDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);
    private static final int TOP_K = 4; // Number of top documents to retrieve
    private static final int FETCH_MULTIPLIER = 3; // Over-fetch so duplicate chunks can be dropped
    private static final double SIMILARITY_THRESHOLD = 0.3; // Similarity threshold for filtering documents

    private final VectorStore vectorStore;
    private final ChatClient chatClient;
    private final LanguageDetectionService languageDetectionService;

    public RagService(VectorStore vectorStore, ChatClient chatClient) {
        this(vectorStore, chatClient, new LanguageDetectionService());
    }

    @Autowired
    public RagService(
            VectorStore vectorStore,
            ChatClient chatClient,
            LanguageDetectionService languageDetectionService
    ) {
        this.vectorStore = vectorStore;
        this.chatClient = chatClient;
        this.languageDetectionService = languageDetectionService;
    }

    public record RagAnswerResult(String answer, List<SourceCitationDTO> sources) {}

    public String answerWithRag(String query, String language) {
        return answerWithCitations(query, language).answer();
    }

    public RagAnswerResult answerWithCitations(String query, String language) {
        return answerWithCitations(query, language, null, null);
    }

    /**
     * KV-072: RAG answer restricted to chunks matching the optional crop / category metadata, in
     * addition to the language filter. Blank crop/category mean "no restriction".
     */
    public RagAnswerResult answerWithCitations(String query, String language, String crop, String category) {
        String resolvedLang = languageDetectionService.detect(query, language);

        // 1. Retrieve similar documents (language-filtered with cross-lingual fallback)
        List<Document> docs = retrieve(query, MetadataFilter.of(resolvedLang, crop, category),
                TOP_K, SIMILARITY_THRESHOLD, true);

        // 2. Map retrieved documents to source citations
        List<SourceCitationDTO> citations = docs.stream()
                .map(SourceCitationDTO::from)
                .toList();

        // 3. Build prompt and call LLM
        String answer = generateAnswerFromDocs(query, resolvedLang, docs);
        return new RagAnswerResult(answer, citations);
    }

    /**
     * KV-053 / KV-071 / KV-072: top-K retrieval with metadata filtering.
     *
     * <p>Over-fetches {@code topK * FETCH_MULTIPLIER} candidates, drops duplicate chunk texts and
     * returns at most {@code topK}. When the filtered search finds nothing and
     * {@code crossLingualFallback} is true, the language condition is dropped (crop/category are
     * kept) and the search is repeated across all languages.
     */
    public List<Document> retrieve(String query, MetadataFilter filter, int topK, double similarityThreshold,
                                   boolean crossLingualFallback) {
        MetadataFilter effective = filter != null ? filter : MetadataFilter.none();
        int k = topK > 0 ? topK : TOP_K;
        List<Document> docs = List.of();
        try {
            docs = search(query, effective, k, similarityThreshold);
            if ((docs == null || docs.isEmpty()) && crossLingualFallback && effective.normalizedLanguage() != null) {
                // Cross-lingual fallback using multilingual Gemini embeddings
                docs = search(query, effective.withoutLanguage(), k, similarityThreshold);
            }
            if (docs == null) {
                docs = List.of();
            }
        } catch (Exception ex) {
            log.warn("Vector retrieval unavailable for query='{}': {}", query, ex.getMessage());
            docs = List.of();
        }

        // Repeated ingestion can store the same chunk several times; keep only distinct
        // chunks so users never see the same citation twice and the prompt stays lean.
        docs = deduplicateAndLimit(docs, k);
        log.info("RAG retrieval: query='{}', filter={}, docs_found={}", query, effective, docs.size());
        for (Document doc : docs) {
            log.info("Retrieved document: title='{}', score={}", doc.getMetadata().get("title"), doc.getScore());
        }
        return docs;
    }

    private List<Document> search(String query, MetadataFilter filter, int topK, double similarityThreshold) {
        SearchRequest.Builder request = SearchRequest.builder()
                .query(query)
                .topK(topK * FETCH_MULTIPLIER)
                .similarityThreshold(similarityThreshold);
        var expression = filter.toExpression();
        if (expression != null) {
            request.filterExpression(expression);
        }
        return vectorStore.similaritySearch(request.build());
    }

    private List<Document> deduplicateAndLimit(List<Document> docs, int limit) {
        if (docs == null || docs.isEmpty()) {
            return List.of();
        }
        Map<String, Document> distinct = new LinkedHashMap<>();
        for (Document doc : docs) {
            String text = doc.getText() != null ? doc.getText() : "";
            String key = text.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
            if (key.isEmpty()) {
                key = doc.getId() != null ? doc.getId() : String.valueOf(distinct.size());
            }
            distinct.putIfAbsent(key, doc);
            if (distinct.size() == limit) {
                break;
            }
        }
        return List.copyOf(distinct.values());
    }

    private String generateAnswerFromDocs(String query, String resolvedLang, List<Document> docs) {
        // 2. Build context string
        String context = docs.isEmpty() ? "" :
                docs.stream().map(d -> "* " + d.getText())
                        .collect(Collectors.joining("\n\n"));

        // 3. Language Instruction
        String langInstruction = languageDetectionService.instructionFor(resolvedLang);

        // 4. Build augmented prompt
        String contextBlock = docs.isEmpty()
                ? "(No relevant documents found. Answer from general knowledge but note the limitation.)"
                : context;

        String prompt = String.format("""
                Language Instruction: 
                %s
                
                You are KrishiVaani AI, a trusted agricultural assistant for Indian farmers.
                Answer ONLY based on the provided context. If context is insufficient, say so clearly.
                
                Formatting Guidelines:
                - Use bullet points (*) and numbered steps.
                - Do NOT use markdown tables or pipe symbols ().
                - Keep chemical/fertilizer terms understandable for farmers.
                
                Retrieved Agricultural Context:
                %s
                
                Farmer's Question:
                %s
                
                """, langInstruction, contextBlock, query);

        // 5. Call LLM
        String response = chatClient.prompt().user(prompt).call().content();
        if (response == null || response.isBlank()) {
            return "KrishiVaani AI was unable to generate a answer. Please rephrase your question or try again later.";
        }
        return response.trim();
    }
}
