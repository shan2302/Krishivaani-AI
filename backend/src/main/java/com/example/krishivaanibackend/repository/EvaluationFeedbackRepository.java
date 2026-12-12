package com.example.krishivaanibackend.repository;

import com.example.krishivaanibackend.entity.EvaluationFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EvaluationFeedbackRepository extends JpaRepository<EvaluationFeedback, Long> {
    List<EvaluationFeedback> findAllByOrderByCreatedAtDesc();
    List<EvaluationFeedback> findByLanguageOrderByCreatedAtDesc(String language);
}
