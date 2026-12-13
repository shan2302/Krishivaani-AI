package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.repository.AgriculturalDocumentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeServiceTest {

    @Mock
    private AgriculturalDocumentRepository documentRepository;

    @Mock
    private DocumentIngestionPipeline ingestionPipeline;

    @Mock
    private VectorStore vectorStore;

    @InjectMocks
    private KnowledgeServiceImpl knowledgeService;

    @Captor
    private ArgumentCaptor<SearchRequest> searchRequestCaptor;

    @Captor
    private ArgumentCaptor<AgriculturalDocument> documentEntityCaptor;

    @Test
    @DisplayName("ingestFile saves entity and stores chunks via pipeline")
    void ingestFile_happyPath_savesAndEmbedsChunks() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "wheat-guide.txt",
                "text/plain",
                "Apply Propiconazole 25 EC at 1 ml/litre.".getBytes(StandardCharsets.UTF_8)
        );
        List<Document> extracted = List.of(new Document("Apply Propiconazole 25 EC at 1 ml/litre."));
        AgriculturalDocument savedEntity = new AgriculturalDocument(
                "Wheat Guide", "Apply Propiconazole 25 EC at 1 ml/litre.", "pest-control", "ICAR");

        when(ingestionPipeline.extractDocuments(file)).thenReturn(extracted);
        when(documentRepository.save(any(AgriculturalDocument.class))).thenReturn(savedEntity);
        when(ingestionPipeline.chunkAndStore(eq(extracted), eq(savedEntity), eq("https://icar.org.in"), any())).thenReturn(2);

        KnowledgeService.IngestResult result = knowledgeService.ingestFile(
                file, "Wheat Guide", "pest-control", "ICAR", "https://icar.org.in");

        assertThat(result.document()).isSameAs(savedEntity);
        assertThat(result.chunksStored()).isEqualTo(2);
        verify(documentRepository).save(documentEntityCaptor.capture());
        assertThat(documentEntityCaptor.getValue().getTitle()).isEqualTo("Wheat Guide");
    }

    @Test
    @DisplayName("ingestFile falls back to filename when title is blank")
    void ingestFile_blankTitle_usesOriginalFilename() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "soil-health-card.pdf",
                "application/pdf",
                "dummy-content".getBytes(StandardCharsets.UTF_8)
        );
        when(ingestionPipeline.extractDocuments(file)).thenReturn(List.of(new Document("Lime soil if pH < 6.0")));
        when(documentRepository.save(any(AgriculturalDocument.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(ingestionPipeline.chunkAndStore(any(), any(), eq(null), any())).thenReturn(1);

        KnowledgeService.IngestResult result = knowledgeService.ingestFile(
                file, "   ", "soil-health", "GoI", null);

        assertThat(result.document().getTitle()).isEqualTo("soil-health-card.pdf");
    }

    @Test
    @DisplayName("ingestText persists document and calls ingestPlainText")
    void ingestText_happyPath_persistsAndIngests() {
        AgriculturalDocument saved = new AgriculturalDocument(
                "Drip Irrigation", "Cotton needs 600-700 mm water.", "irrigation", "TNAU");
        when(documentRepository.save(any(AgriculturalDocument.class))).thenReturn(saved);
        when(ingestionPipeline.ingestPlainText(saved, null)).thenReturn(1);

        KnowledgeService.IngestResult result = knowledgeService.ingestText(
                "  Drip Irrigation  ", "Cotton needs 600-700 mm water.", "irrigation", "TNAU", null);

        assertThat(result.chunksStored()).isEqualTo(1);
        verify(documentRepository).save(documentEntityCaptor.capture());
        assertThat(documentEntityCaptor.getValue().getTitle()).isEqualTo("Drip Irrigation");
    }

    @Test
    @DisplayName("retrieveCitations maps Spring AI Documents into SourceCitationDTOs")
    void retrieveCitations_happyPath_mapsMetadataAndScore() {
        String longText = "A".repeat(250);
        Document aiDoc = Document.builder()
                .id("vec-1")
                .text(longText)
                .metadata(Map.of(
                        "title", "Wheat Rust Control",
                        "source", "ICAR Guide",
                        "category", "pest-control",
                        "page", 12,
                        "chunkId", "7-chunk-0",
                        "sourceUrl", "https://icar.org.in/wheat"
                ))
                .score(0.89)
                .build();

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(aiDoc));

        List<SourceCitationDTO> citations = knowledgeService.retrieveCitations("wheat rust", 3, 0.5);

        assertThat(citations).hasSize(1);
        SourceCitationDTO citation = citations.get(0);
        assertThat(citation.getTitle()).isEqualTo("Wheat Rust Control");
        assertThat(citation.getSource()).isEqualTo("ICAR Guide");
        assertThat(citation.getPage()).isEqualTo(12);
        assertThat(citation.getChunkId()).isEqualTo("7-chunk-0");
        assertThat(citation.getSourceUrl()).isEqualTo("https://icar.org.in/wheat");
        assertThat(citation.getScore()).isEqualTo(0.89);
        assertThat(citation.getExcerpt()).hasSize(220).endsWith("...");

        verify(vectorStore).similaritySearch(searchRequestCaptor.capture());
        assertThat(searchRequestCaptor.getValue().getTopK()).isEqualTo(3);
        assertThat(searchRequestCaptor.getValue().getSimilarityThreshold()).isEqualTo(0.5);
    }

    @Test
    @DisplayName("retrieveCitations returns empty list when VectorStore finds no matches")
    void retrieveCitations_emptyResults_returnsEmptyList() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        List<SourceCitationDTO> citations = knowledgeService.retrieveCitations("unknown crop", 4, 0.3);

        assertThat(citations).isEmpty();
    }

    @Test
    @DisplayName("retrieveRelevantDocuments applies defaults when topK or threshold is invalid")
    void retrieveRelevantDocuments_invalidTopKAndThreshold_usesDefaults() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        knowledgeService.retrieveRelevantDocuments("paddy blast", 0, 1.5);

        verify(vectorStore).similaritySearch(searchRequestCaptor.capture());
        assertThat(searchRequestCaptor.getValue().getTopK()).isEqualTo(KnowledgeServiceImpl.DEFAULT_TOP_K);
        assertThat(searchRequestCaptor.getValue().getSimilarityThreshold())
                .isEqualTo(KnowledgeServiceImpl.DEFAULT_SIMILARITY_THRESHOLD);
    }
}