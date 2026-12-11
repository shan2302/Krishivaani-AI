package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.ExperimentLog;
import com.example.krishivaanibackend.repository.ExperimentLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExperimentLoggingServiceTest {

    @Mock private ExperimentLogRepository repository;
    @InjectMocks private ExperimentLoggingService service;

    @Test
    void measureAndLog_recordsLatencyAndDocCount() {
        when(repository.save(any(ExperimentLog.class))).thenAnswer(inv -> inv.getArgument(0));

        ExperimentLog log = service.measureAndLog("B_RAG", "Wheat rust?", "en",
                () -> new ExperimentLoggingService.ExperimentExecution("Use Propiconazole", 3));

        assertThat(log.getExperimentType()).isEqualTo("B_RAG");
        assertThat(log.getRetrievedDocCount()).isEqualTo(3);
        assertThat(log.getLatencyMs()).isGreaterThanOrEqualTo(0L);
        verify(repository).save(any(ExperimentLog.class));
    }

    @Test
    void getAllLogs_filtersByTypeWhenProvided() {
        when(repository.findByExperimentTypeOrderByCreatedAtDesc("A_LLM_ONLY")).thenReturn(List.of());
        when(repository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());

        service.getAllLogs("A_LLM_ONLY");
        service.getAllLogs(null);

        verify(repository).findByExperimentTypeOrderByCreatedAtDesc("A_LLM_ONLY");
        verify(repository).findAllByOrderByCreatedAtDesc();
    }
}
