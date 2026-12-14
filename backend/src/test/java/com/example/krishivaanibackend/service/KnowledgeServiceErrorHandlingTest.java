package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KnowledgeServiceErrorHandlingTest {

    @Mock
    private AgriculturalDocumentRepository documentRepository;

    @Mock
    private DocumentIngestionPipeline ingestionPipeline;

    @Mock
    private VectorStore vectorStore;

    @InjectMocks
    private KnowledgeServiceImpl knowledgeService;

    @Captor
    private ArgumentCaptor<List<Document>> chunksCaptor;

    @Test
    @DisplayName("ingestFile with null file throws KnowledgeIngestionException and performs no DB/vector calls")
    void ingestFile_nullFile_throwsAndHasNoInteractions() {
        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestFile(null, "Title", "soil-health", "ICAR", null)
        );

        assertThat(ex.getMessage()).contains("null or empty");
        verifyNoInteractions(documentRepository, ingestionPipeline, vectorStore);
    }

    @Test
    @DisplayName("ingestFile with empty file throws KnowledgeIngestionException and performs no DB/vector calls")
    void ingestFile_emptyFile_throwsAndHasNoInteractions() {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestFile(emptyFile, "Title", "soil-health", "ICAR", null)
        );

        verifyNoInteractions(documentRepository, ingestionPipeline, vectorStore);
    }

    @Test
    @DisplayName("ingestFile stops before DB save when file extraction fails")
    void ingestFile_extractionFailure_skipsDatabaseSave() {
        MockMultipartFile corruptPdf = new MockMultipartFile(
                "file", "corrupt.pdf", "application/pdf", "bad-bytes".getBytes(StandardCharsets.UTF_8));
        when(ingestionPipeline.extractDocuments(corruptPdf))
                .thenThrow(new KnowledgeIngestionException("Corrupt PDF stream"));

        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestFile(corruptPdf, "Corrupt Doc", "pest-control", "ICAR", null)
        );

        assertThat(ex.getMessage()).contains("Corrupt PDF");
        verify(ingestionPipeline).extractDocuments(corruptPdf);
        verifyNoInteractions(documentRepository, vectorStore);
    }

    @Test
    @DisplayName("ingestText with blank title or content throws without hitting repository or pipeline")
    void ingestText_blankInput_throwsWithoutInteractions() {
        assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestText("  ", "Valid content", "irrigation", "TNAU", null)
        );
        assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestText("Valid Title", "", "irrigation", "TNAU", null)
        );

        verifyNoInteractions(documentRepository, ingestionPipeline, vectorStore);
    }

    @Test
    @DisplayName("ingestText propagates embedding/vector-store failure from pipeline")
    void ingestText_embeddingFailure_throwsKnowledgeIngestionException() {
        AgriculturalDocument saved = new AgriculturalDocument("Title", "Body content", "soil-health", "ICAR");
        when(documentRepository.save(any(AgriculturalDocument.class))).thenReturn(saved);
        doThrow(new KnowledgeIngestionException("Gemini embedding 429 rate limit"))
                .when(ingestionPipeline).ingestPlainText(saved, null);

        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestText("Title", "Body content", "soil-health", "ICAR", null)
        );

        assertThat(ex.getMessage()).contains("rate limit");
        verify(documentRepository).save(any(AgriculturalDocument.class));
        verify(ingestionPipeline).ingestPlainText(saved, null);
    }

    @Test
    @DisplayName("ingestFile removes partial vectors and the document row when chunk storage fails")
    void ingestFile_storeFailure_removesPartialUpload() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "hi.txt", "text/plain", "धान".getBytes(StandardCharsets.UTF_8));
        List<Document> extracted = List.of(new Document("धान की खेती"));
        AgriculturalDocument saved = new AgriculturalDocument("Title", "धान की खेती", "crops", "ICAR");
        when(ingestionPipeline.extractDocuments(file)).thenReturn(extracted);
        when(documentRepository.save(any(AgriculturalDocument.class))).thenReturn(saved);
        when(ingestionPipeline.chunkAndStore(eq(extracted), eq(saved), isNull(), any()))
                .thenThrow(new KnowledgeIngestionException("429 quota"));

        assertThrows(KnowledgeIngestionException.class,
                () -> knowledgeService.ingestFile(file, "Title", "crops", "ICAR", null, "hi", null));

        verify(vectorStore).delete(any(org.springframework.ai.vectorstore.filter.Filter.Expression.class));
        verify(documentRepository).delete(saved);
    }

    @Test
    @DisplayName("retrieveCitations rejects null or blank query with IllegalArgumentException")
    void retrieveCitations_nullOrBlankQuery_throwsAndSkipsVectorStore() {
        assertThrows(IllegalArgumentException.class, () -> knowledgeService.retrieveCitations(null, 4, 0.3));
        assertThrows(IllegalArgumentException.class, () -> knowledgeService.retrieveCitations("   ", 4, 0.3));

        verifyNoInteractions(vectorStore);
    }

    @Test
    @DisplayName("retrieveCitations propagates VectorStore runtime failure")
    void retrieveCitations_vectorStoreFailure_propagatesException() {
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenThrow(new RuntimeException("PgVector connection refused"));

        RuntimeException ex = assertThrows(
                RuntimeException.class,
                () -> knowledgeService.retrieveCitations("wheat rust", 4, 0.3)
        );

        assertThat(ex.getMessage()).contains("PgVector connection refused");
    }

    @Test
    @DisplayName("DocumentIngestionPipeline wraps VectorStore.add failures and preserves metadata on chunks")
    void pipeline_vectorStoreAddFails_wrapsExceptionAndCapturesChunks() {
        VectorStore mockStore = mock(VectorStore.class);
        DocumentIngestionPipeline realPipeline = new DocumentIngestionPipeline(mockStore, 500, 200, 20, 500);

        AgriculturalDocument entity = new AgriculturalDocument(
                "Soil pH Guide",
                "Apply 2 tonnes lime per hectare when soil pH drops below 6.0.",
                "soil-health",
                "ICAR"
        );

        doThrow(new RuntimeException("PgVector write failed")).when(mockStore).add(anyList());

        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> realPipeline.ingestPlainText(entity, "https://icar.org.in/soil")
        );

        assertThat(ex.getCause()).hasMessage("PgVector write failed");
        verify(mockStore).add(chunksCaptor.capture());
        assertThat(chunksCaptor.getValue()).isNotEmpty();
        assertThat(chunksCaptor.getValue().get(0).getMetadata())
                .containsEntry("title", "Soil pH Guide")
                .containsEntry("source", "ICAR")
                .containsEntry("sourceUrl", "https://icar.org.in/soil");
    }

    @Test
    @DisplayName("DocumentIngestionPipeline wraps IOException from unreadable MultipartFile")
    void pipeline_ioExceptionDuringRead_throwsKnowledgeIngestionException() throws IOException {
        VectorStore mockStore = mock(VectorStore.class);
        DocumentIngestionPipeline realPipeline = new DocumentIngestionPipeline(mockStore, 500, 200, 20, 500);

        MultipartFile brokenFile = mock(MultipartFile.class);
        when(brokenFile.isEmpty()).thenReturn(false);
        when(brokenFile.getOriginalFilename()).thenReturn("broken.txt");
        when(brokenFile.getInputStream()).thenThrow(new IOException("Disk read error"));

        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> realPipeline.extractDocuments(brokenFile)
        );

        assertThat(ex.getMessage()).contains("Failed to read uploaded file");
        assertThat(ex.getCause()).isInstanceOf(IOException.class);
        verifyNoInteractions(mockStore);
    }
}