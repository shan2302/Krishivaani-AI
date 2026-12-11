package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.repository.AgriculturalDocumentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmbeddingServiceTest {

    @Mock private AgriculturalDocumentRepository documentRepository;
    @Mock private VectorStore vectorStore;

    @InjectMocks
    private EmbeddingService embeddingService;

    @Test
    void embedAll_whenEmpty_autoSeedsAndStoresVectors() {
        AgriculturalDocument seed = new AgriculturalDocument("Wheat Rust Control", "Content", "pest-control", "ICAR");
        when(documentRepository.count()).thenReturn(0L);
        when(documentRepository.findAll()).thenReturn(List.of(seed));

        int count = embeddingService.embedAll();

        assertThat(count).isEqualTo(1);
        verify(documentRepository).saveAll(anyList());
        verify(vectorStore).add(anyList());
    }

    @Test
    void embedAndStore_singleDocument_writesExpectedMetadata() {
        AgriculturalDocument doc = new AgriculturalDocument("Soil pH", "Apply lime.", "soil-health", "GoI");

        embeddingService.embedAndStore(doc);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        assertThat(captor.getValue().get(0).getMetadata())
                .containsEntry("title", "Soil pH")
                .containsEntry("category", "soil-health");
    }
}
