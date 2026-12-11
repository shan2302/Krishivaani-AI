package com.example.krishivaanibackend.repository;

import com.example.krishivaanibackend.entity.ExperimentLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExperimentLogRepository extends JpaRepository<ExperimentLog, Long> {
    List<ExperimentLog> findByExperimentTypeOrderByCreatedAtDesc(String experimentType);
    List<ExperimentLog> findAllByOrderByCreatedAtDesc();
}
