package com.fieldwise.farmingassistant.rag;

import org.springframework.ai.document.Document;

import java.util.HashMap;
import java.util.Map;

/**
 * Module 5 — Model representing a parsed knowledge record from the farming-kb corpus.
 */
public record KnowledgeRecord(
        String id,
        String crop,
        String topic,
        String applicableRegion,
        String karnatakaApplicability,
        String sourceOrganization,
        String documentTitle,
        String url,
        String evidenceStatus,
        String content,
        Map<String, Object> metadata
) {
    /**
     * Converts this knowledge record into a Spring AI Document with extracted metadata.
     */
    public Document toDocument() {
        Map<String, Object> meta = new HashMap<>(metadata);
        meta.put("recordId", id);
        meta.put("crop", crop);
        meta.put("topic", topic);
        meta.put("applicableRegion", applicableRegion);
        meta.put("karnatakaApplicability", karnatakaApplicability);
        meta.put("sourceOrganization", sourceOrganization);
        meta.put("documentTitle", documentTitle);
        meta.put("url", url);
        meta.put("evidenceStatus", evidenceStatus);
        return new Document(id, content, meta);
    }
}
