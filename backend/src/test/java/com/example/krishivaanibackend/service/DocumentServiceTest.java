package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    @Mock
    private EmbeddingService embeddingService;

    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        documentService = new DocumentService(embeddingService);
    }

    @Test
    void uploadDocument_whenEmbeddingSucceeds_returnsEmbeddingSuccessTrue() {
        AgriculturalDocument saved = new AgriculturalDocument(
                "Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");
        when(embeddingService.saveDocument("Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR"))
                .thenReturn(saved);

        DocumentService.DocumentUploadResult result = documentService.uploadDocument(
                "Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");

        assertThat(result.document()).isSameAs(saved);
        assertThat(result.embeddingSuccess()).isTrue();
        verify(embeddingService).saveDocument("Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");
        verify(embeddingService).embedAndStore(saved);
    }

    @Test
    void uploadDocument_whenEmbeddingThrows_stillReturnsSavedDocWithEmbeddingSuccessFalse() {
        AgriculturalDocument saved = new AgriculturalDocument(
                "Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");
        when(embeddingService.saveDocument("Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR"))
                .thenReturn(saved);
        doThrow(new RuntimeException("Embedding API timeout"))
                .when(embeddingService).embedAndStore(saved);

        DocumentService.DocumentUploadResult result = documentService.uploadDocument(
                "Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");

        assertThat(result.document()).isSameAs(saved);
        assertThat(result.embeddingSuccess()).isFalse();
        verify(embeddingService).saveDocument("Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");
        verify(embeddingService).embedAndStore(saved);
    }
}
