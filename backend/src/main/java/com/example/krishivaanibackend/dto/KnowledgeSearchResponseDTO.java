package com.example.krishivaanibackend.dto;

import java.util.List;

public record KnowledgeSearchResponseDTO(
        String query,
        int totalResults,
        List<SourceCitationDTO> citations
) {}