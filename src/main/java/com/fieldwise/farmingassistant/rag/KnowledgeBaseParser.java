package com.fieldwise.farmingassistant.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Module 5 — Parser for FieldWise farming-kb text files.
 * Discovers and parses [RECORD-ID] ... --- records from classpath resources.
 */
@Component
public class KnowledgeBaseParser {

    private static final Logger logger = LoggerFactory.getLogger(KnowledgeBaseParser.class);
    private static final Pattern RECORD_ID_PATTERN = Pattern.compile("^\\[([A-Z0-9\\-_]+)\\]", Pattern.MULTILINE);

    /**
     * Parses all provided resources, ensuring no duplicate IDs across the corpus
     * and that the corpus is non-empty.
     */
    public List<KnowledgeRecord> parseAll(Resource[] resources) {
        if (resources == null || resources.length == 0) {
            throw new KnowledgeBaseParseException("Knowledge base corpus is empty: no resources found.");
        }

        List<KnowledgeRecord> allRecords = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        for (Resource resource : resources) {
            String filename = resource.getFilename() != null ? resource.getFilename() : resource.getDescription();
            try {
                String text;
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                    text = reader.lines().collect(Collectors.joining("\n"));
                }
                List<KnowledgeRecord> records = parseContent(text, filename, seenIds);
                allRecords.addAll(records);
            } catch (KnowledgeBaseParseException e) {
                throw e;
            } catch (Exception e) {
                throw new KnowledgeBaseParseException("Failed to read knowledge resource: " + filename + " - " + e.getMessage(), e);
            }
        }

        if (allRecords.isEmpty()) {
            throw new KnowledgeBaseParseException("Knowledge base corpus is empty: 0 valid records found in provided resources.");
        }

        logger.info("Parsed {} total knowledge records across {} resources.", allRecords.size(), resources.length);
        return allRecords;
    }

    /**
     * Parses raw text content (single file or string) into knowledge records.
     */
    public List<KnowledgeRecord> parseContent(String content, String sourceDescription, Set<String> seenIds) {
        if (content == null || content.isBlank()) {
            return Collections.emptyList();
        }

        List<KnowledgeRecord> records = new ArrayList<>();
        // Split by delimiter '---' at start of line
        String[] chunks = content.split("(?m)^---\\s*$");

        for (int i = 0; i < chunks.length; i++) {
            String chunk = chunks[i].trim();
            if (chunk.isEmpty()) {
                continue;
            }

            KnowledgeRecord record = parseRecord(chunk, sourceDescription, seenIds);
            records.add(record);
        }

        return records;
    }

    /**
     * Parses an individual record chunk.
     */
    public KnowledgeRecord parseRecord(String chunk, String sourceDescription, Set<String> seenIds) {
        Matcher idMatcher = RECORD_ID_PATTERN.matcher(chunk);
        if (!idMatcher.find()) {
            String preview = chunk.length() > 80 ? chunk.substring(0, 80) + "..." : chunk;
            throw new KnowledgeBaseParseException("Malformed record missing [RECORD-ID] in " + sourceDescription + ": " + preview);
        }

        String recordId = idMatcher.group(1).trim();
        if (recordId.isBlank()) {
            throw new KnowledgeBaseParseException("Empty record ID in " + sourceDescription);
        }

        if (seenIds != null) {
            if (seenIds.contains(recordId)) {
                throw new KnowledgeBaseParseException("Duplicate record ID detected: [" + recordId + "] in " + sourceDescription);
            }
            seenIds.add(recordId);
        }

        String crop = null;
        String topic = null;
        String applicableRegion = null;
        String karnatakaApplicability = null;
        String sourceOrganization = null;
        String documentTitle = null;
        String url = null;
        List<String> evidenceStatuses = new ArrayList<>();
        Map<String, Object> extraMetadata = new HashMap<>();

        String[] lines = chunk.split("\r?\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            String lower = line.toLowerCase();

            if (lower.startsWith("crop:")) {
                crop = line.substring(5).trim();
            } else if (lower.startsWith("topic:")) {
                topic = line.substring(6).trim();
            } else if (lower.startsWith("applicable region / conditions:")) {
                applicableRegion = line.substring(31).trim();
            } else if (lower.startsWith("applicable region:")) {
                if (applicableRegion == null) {
                    applicableRegion = line.substring(18).trim();
                }
            } else if (lower.startsWith("karnataka applicability:")) {
                karnatakaApplicability = line.substring(24).trim();
            } else if (lower.startsWith("source organization:")) {
                sourceOrganization = line.substring(20).trim();
            } else if (lower.startsWith("document title:")) {
                documentTitle = line.substring(15).trim();
            } else if (lower.startsWith("url:")) {
                url = line.substring(4).trim();
            } else if (lower.startsWith("evidence status / scope:")) {
                evidenceStatuses.add(line.substring(24).trim());
            } else if (lower.startsWith("evidence status:")) {
                evidenceStatuses.add(line.substring(16).trim());
            } else if (lower.startsWith("causal organism:")) {
                extraMetadata.put("causalOrganism", line.substring(16).trim());
            } else if (lower.startsWith("growth stage:")) {
                extraMetadata.put("growthStage", line.substring(13).trim());
            }
        }

        // Validate required fields
        if (crop == null || crop.isBlank()) {
            throw new KnowledgeBaseParseException("Missing required field 'Crop' in record [" + recordId + "] (" + sourceDescription + ")");
        }
        if (topic == null || topic.isBlank()) {
            throw new KnowledgeBaseParseException("Missing required field 'Topic' in record [" + recordId + "] (" + sourceDescription + ")");
        }

        // Missing evidence status must mean "not stated", never "verified"
        String evidenceStatus = evidenceStatuses.isEmpty() ? "not stated" : String.join("; ", evidenceStatuses);

        applicableRegion = (applicableRegion != null && !applicableRegion.isBlank()) ? applicableRegion : "not stated";
        karnatakaApplicability = (karnatakaApplicability != null && !karnatakaApplicability.isBlank())
                ? karnatakaApplicability
                : "not stated";
        sourceOrganization = (sourceOrganization != null && !sourceOrganization.isBlank()) ? sourceOrganization : "not stated";
        documentTitle = (documentTitle != null && !documentTitle.isBlank()) ? documentTitle : "not stated";
        url = (url != null && !url.isBlank()) ? url : "not stated";

        String normalizedCrop = normalizeCrop(crop);

        Map<String, Object> metadata = new HashMap<>(extraMetadata);
        metadata.put("recordId", recordId);
        metadata.put("crop", normalizedCrop);
        metadata.put("topic", topic);
        metadata.put("applicableRegion", applicableRegion);
        metadata.put("karnatakaApplicability", karnatakaApplicability);
        metadata.put("sourceOrganization", sourceOrganization);
        metadata.put("documentTitle", documentTitle);
        metadata.put("url", url);
        metadata.put("evidenceStatus", evidenceStatus);

        return new KnowledgeRecord(
                recordId,
                normalizedCrop,
                topic,
                applicableRegion,
                karnatakaApplicability,
                sourceOrganization,
                documentTitle,
                url,
                evidenceStatus,
                chunk,
                metadata
        );
    }

    private String normalizeCrop(String rawCrop) {
        if (rawCrop == null) return "";
        String trimmed = rawCrop.trim();
        if (trimmed.equalsIgnoreCase("Arecanut")) return "Arecanut";
        if (trimmed.equalsIgnoreCase("Cocoa")) return "Cocoa";
        if (trimmed.equalsIgnoreCase("Pepper")) return "Pepper";
        return trimmed;
    }
}
