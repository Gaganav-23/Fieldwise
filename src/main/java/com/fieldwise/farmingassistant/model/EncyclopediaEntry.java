package com.fieldwise.farmingassistant.model;

/**
 * Farmer-safe encyclopedia entry returned by GET /api/encyclopedia.
 * Intentionally excludes internal record IDs, source URLs, document titles,
 * file paths, and internal verification metadata.
 */
public record EncyclopediaEntry(
        String crop,
        String category,
        String subCategory,
        String title,
        String affectedParts,
        String peakConditions,
        String growthStage,
        String sourceOrganization,
        String summary
) {
}
