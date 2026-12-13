package com.example.krishivaanibackend.service;

import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * KV-072: optional metadata filter for vector retrieval.
 *
 * <p>Each non-blank field becomes an equality condition and the conditions are AND-ed. Values are
 * normalised the same way ingestion writes them ({@link ChunkMetadataTagger}), so {@code crop=paddy}
 * matches chunks tagged {@code Rice}. {@code crop} is stored on chunks as a list; PgVector
 * translates {@code crop == 'Rice'} to the jsonpath {@code $.crop == "Rice"}, which in PostgreSQL's
 * default lax mode matches any element of the list.
 */
public record MetadataFilter(String language, String crop, String category) {

    public static MetadataFilter none() {
        return new MetadataFilter(null, null, null);
    }

    public static MetadataFilter of(String language, String crop, String category) {
        return new MetadataFilter(language, crop, category);
    }

    /** Same filter without the language condition (used for the cross-lingual fallback). */
    public MetadataFilter withoutLanguage() {
        return new MetadataFilter(null, crop, category);
    }

    public String normalizedLanguage() {
        return ChunkMetadataTagger.normalizeLanguage(language);
    }

    public String normalizedCrop() {
        List<String> crops = ChunkMetadataTagger.normalizeCrops(crop);
        return crops.isEmpty() ? null : crops.get(0);
    }

    public String normalizedCategory() {
        return category == null || category.isBlank() ? null : category.trim();
    }

    public boolean isEmpty() {
        return normalizedLanguage() == null && normalizedCrop() == null && normalizedCategory() == null;
    }

    /** Spring AI filter expression, or {@code null} when no condition applies. */
    public Filter.Expression toExpression() {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        List<FilterExpressionBuilder.Op> ops = new ArrayList<>();
        if (normalizedLanguage() != null) {
            ops.add(b.eq("language", normalizedLanguage()));
        }
        if (normalizedCrop() != null) {
            ops.add(b.eq("crop", normalizedCrop()));
        }
        if (normalizedCategory() != null) {
            ops.add(b.eq("category", normalizedCategory()));
        }
        if (ops.isEmpty()) {
            return null;
        }
        FilterExpressionBuilder.Op combined = ops.get(0);
        for (int i = 1; i < ops.size(); i++) {
            combined = b.and(combined, ops.get(i));
        }
        return combined.build();
    }
}
