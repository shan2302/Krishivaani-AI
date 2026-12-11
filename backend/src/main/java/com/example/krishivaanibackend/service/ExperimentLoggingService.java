package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.ExperimentLog;
import com.example.krishivaanibackend.repository.ExperimentLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Supplier;

@Service
@Transactional
public class ExperimentLoggingService {

    public record ExperimentExecution(String response, int retrievedDocCount) {}

    private final ExperimentLogRepository repository;

    public ExperimentLoggingService(ExperimentLogRepository repository) {
        this.repository = repository;
    }

    public ExperimentLog measureAndLog(
            String experimentType,
            String query,
            String language,
            Supplier<ExperimentExecution> action
    ) {
        long startNanos = System.nanoTime();
        ExperimentExecution execution = action.get();
        long elapsedMs = Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);

        String safeResponse = execution != null && execution.response() != null ? execution.response() : "";
        int docCount = execution != null ? execution.retrievedDocCount() : 0;

        return repository.save(new ExperimentLog(
                experimentType,
                query,
                language != null ? language : "en",
                safeResponse,
                elapsedMs,
                docCount
        ));
    }

    @Transactional(readOnly = true)
    public List<ExperimentLog> getAllLogs(String experimentType) {
        if (experimentType != null && !experimentType.isBlank()) {
            return repository.findByExperimentTypeOrderByCreatedAtDesc(experimentType.trim());
        }
        return repository.findAllByOrderByCreatedAtDesc();
    }
}
