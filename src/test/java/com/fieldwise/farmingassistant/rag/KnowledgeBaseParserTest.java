package com.fieldwise.farmingassistant.rag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Module 5 — Unit tests for KnowledgeBaseParser.
 * Tests parsing, required fields, evidence status, duplicate detection, and classpath corpus discovery.
 * Does not depend on Ollama or network.
 */
class KnowledgeBaseParserTest {

    private final KnowledgeBaseParser parser = new KnowledgeBaseParser();

    @Test
    @DisplayName("Should parse a valid record and preserve all metadata and full content")
    void testParseValidRecordPreservesAllFields() {
        String recordText = """
                [ARECANUT-DISEASE-001]
                Crop: Arecanut
                Topic: Koleroga Fruit Rot
                Applicable Region / Conditions: Coastal Karnataka and Malnad
                Karnataka Applicability: Karnataka high-rainfall context is stated; treatment use requires local confirmation.
                Source Organization: ICAR-CPCRI
                Document Title: Technical Bulletin on Koleroga
                URL: https://cpcri.icar.gov.in/koleroga
                Evidence Status: Verified by ICAR-CPCRI field trials
                
                Observable Symptoms:
                - Water soaked lesions on developing nuts.
                Recommended Practices:
                - Apply 1% neutral Bordeaux mixture before monsoon.
                Limitations & Referral:
                - Single fallen nut does not confirm fungal rot.
                """;

        Set<String> seenIds = new HashSet<>();
        KnowledgeRecord record = parser.parseRecord(recordText, "test-file.txt", seenIds);

        assertNotNull(record);
        assertEquals("ARECANUT-DISEASE-001", record.id());
        assertEquals("Arecanut", record.crop());
        assertEquals("Koleroga Fruit Rot", record.topic());
        assertEquals("Coastal Karnataka and Malnad", record.applicableRegion());
        assertEquals("Karnataka high-rainfall context is stated; treatment use requires local confirmation.",
                record.karnatakaApplicability());
        assertEquals("ICAR-CPCRI", record.sourceOrganization());
        assertEquals("Technical Bulletin on Koleroga", record.documentTitle());
        assertEquals("https://cpcri.icar.gov.in/koleroga", record.url());
        assertEquals("Verified by ICAR-CPCRI field trials", record.evidenceStatus());
        assertTrue(record.content().contains("Observable Symptoms:"));
        assertTrue(record.content().contains("Apply 1% neutral Bordeaux mixture"));
        assertEquals(record.id(), record.toDocument().getId());
        assertEquals("Arecanut", record.toDocument().getMetadata().get("crop"));
        assertEquals(record.karnatakaApplicability(),
                record.toDocument().getMetadata().get("karnatakaApplicability"));
    }

    @Test
    @DisplayName("Missing evidence status must default to 'not stated' and never 'verified'")
    void testMissingEvidenceStatusDefaultsToNotStated() {
        String recordText = """
                [PEPPER-IRRIG-001]
                Crop: Pepper
                Topic: Summer Irrigation
                Applicable Region: Western Ghats
                Source Organization: ICAR-IISR
                Document Title: Spices Water Management
                URL: https://spices.res.in
                
                Observable Symptoms:
                - Spike shedding during summer drought.
                """;

        KnowledgeRecord record = parser.parseRecord(recordText, "test.txt", new HashSet<>());
        assertEquals("not stated", record.evidenceStatus(), "Missing evidence status must be 'not stated'");
        assertNotEquals("verified", record.evidenceStatus(), "Missing evidence status must never be 'verified'");
    }

    @Test
    @DisplayName("Preserves unverified evidence status and explicit 'No verified source' values")
    void testExplicitEvidenceStatusAndNoVerifiedSourcePreserved() {
        String recordText = """
                [COCOA-DISEASE-003]
                Crop: Cocoa
                Topic: Pink Disease
                Applicable Region / Conditions: Karnataka cocoa tracts; unverified
                Evidence Status: The symptoms and recommendations in this record remain unverified.
                Evidence Status: Not verified against the cited TNAU cocoa page; the page does not cover Pink Disease.
                Document Title: No claim-specific source identified
                URL: No verified source
                
                Observable Symptoms:
                - Salmon pink crust on branch fork.
                """;

        KnowledgeRecord record = parser.parseRecord(recordText, "test.txt", new HashSet<>());
        assertEquals("COCOA-DISEASE-003", record.id());
        assertEquals("Cocoa", record.crop());
        assertTrue(record.evidenceStatus().contains("unverified"), "Must preserve unverified evidence status");
        assertEquals("No verified source", record.url(), "Must preserve 'No verified source' without inventing URLs");
        assertEquals("No claim-specific source identified", record.documentTitle());
    }

    @Test
    @DisplayName("Throws KnowledgeBaseParseException when record ID is missing")
    void testMissingRecordIdThrowsException() {
        String malformed = """
                Crop: Arecanut
                Topic: General Care
                Content with no bracketed ID.
                """;

        assertThrows(KnowledgeBaseParseException.class, () ->
                parser.parseRecord(malformed, "bad.txt", new HashSet<>()));
    }

    @Test
    @DisplayName("Throws KnowledgeBaseParseException when required field 'Crop' is missing")
    void testMissingCropThrowsException() {
        String malformed = """
                [ARECANUT-009]
                Topic: General Care
                No crop line here.
                """;

        assertThrows(KnowledgeBaseParseException.class, () ->
                parser.parseRecord(malformed, "bad.txt", new HashSet<>()));
    }

    @Test
    @DisplayName("Throws KnowledgeBaseParseException when required field 'Topic' is missing")
    void testMissingTopicThrowsException() {
        String malformed = """
                [ARECANUT-010]
                Crop: Arecanut
                No topic line here.
                """;

        assertThrows(KnowledgeBaseParseException.class, () ->
                parser.parseRecord(malformed, "bad.txt", new HashSet<>()));
    }

    @Test
    @DisplayName("Throws KnowledgeBaseParseException when duplicate record ID is detected")
    void testDuplicateIdThrowsException() {
        String content = """
                [DUP-001]
                Crop: Arecanut
                Topic: First
                First record.
                ---
                [DUP-001]
                Crop: Arecanut
                Topic: Second
                Duplicate record.
                """;

        Set<String> seenIds = new HashSet<>();
        assertThrows(KnowledgeBaseParseException.class, () ->
                parser.parseContent(content, "dup-test.txt", seenIds));
    }

    @Test
    @DisplayName("Throws KnowledgeBaseParseException when corpus resources are empty")
    void testEmptyCorpusThrowsException() {
        assertThrows(KnowledgeBaseParseException.class, () -> parser.parseAll(new Resource[0]));
    }

    @Test
    @DisplayName("Discovers and successfully parses real classpath knowledge base without hardcoding exact file counts")
    void testClasspathCorpusDiscovery() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath*:data/farming-kb/**/*.txt");

        assertTrue(resources.length > 0, "Classpath must contain knowledge base files under data/farming-kb/**/*.txt");

        List<KnowledgeRecord> records = parser.parseAll(resources);
        assertNotNull(records);
        assertFalse(records.isEmpty(), "Parsed records must not be empty");

        Set<String> cropsFound = new HashSet<>();
        Set<String> ids = new HashSet<>();

        for (KnowledgeRecord r : records) {
            assertNotNull(r.id(), "Record ID must not be null");
            assertFalse(r.id().isBlank(), "Record ID must not be blank");
            assertTrue(ids.add(r.id()), "All record IDs across classpath corpus must be unique: " + r.id());

            assertNotNull(r.crop(), "Crop must not be null");
            assertFalse(r.crop().isBlank(), "Crop must not be blank");
            cropsFound.add(r.crop());

            assertNotNull(r.topic(), "Topic must not be null");
            assertFalse(r.topic().isBlank(), "Topic must not be blank");
            assertNotNull(r.karnatakaApplicability(), "Karnataka applicability must not be null");
            assertFalse(r.karnatakaApplicability().isBlank(), "Karnataka applicability must not be blank");
            assertNotEquals("not stated", r.karnatakaApplicability(),
                    "Every corpus record must be explicitly classified for Karnataka applicability: " + r.id());

            assertNotNull(r.content(), "Content must not be null");
            assertFalse(r.content().isBlank(), "Content must not be blank");
        }

        // Verify that expected crops are present
        assertTrue(cropsFound.contains("Arecanut"), "Arecanut records must be present in knowledge base");
        assertTrue(cropsFound.contains("Cocoa"), "Cocoa records must be present in knowledge base");
        assertTrue(cropsFound.contains("Pepper"), "Pepper records must be present in knowledge base");
    }
}
