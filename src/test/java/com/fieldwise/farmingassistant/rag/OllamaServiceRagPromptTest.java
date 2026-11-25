package com.fieldwise.farmingassistant.rag;

import com.fieldwise.farmingassistant.service.KnowledgeBaseService;
import com.fieldwise.farmingassistant.service.OllamaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Module 5 — Unit tests for OllamaService RAG prompt generation.
 * Tests that retrieved evidence, hidden citations, empty-result behavior, cross-crop prevention,
 * and diagnostic safety are properly enforced in prompts.
 * Does not depend on Ollama or network.
 */
@ExtendWith(MockitoExtension.class)
class OllamaServiceRagPromptTest {

    @Mock
    private ChatClient chatClient;

    @Mock
    private KnowledgeBaseService knowledgeBaseService;

    private OllamaService ollamaService;

    @BeforeEach
    void setUp() {
        ollamaService = new OllamaService(chatClient, knowledgeBaseService);
    }

    @Test
    @DisplayName("Relevant results: Prompt includes internal evidence but strictly forbids farmer-facing citations and verification wording")
    void testPromptWithRelevantResultsHidesCitationsAndRetainsInternalEvidence() {
        Document doc = new Document(
                "ARECANUT-DISEASE-003",
                "Yellow Leaf Disease (YLD) caused by Candidatus Phytoplasma, transmitted by Proutista moesta and Stephanitis typica. Symptoms: conspicuous yellowing with dark necrotic streaks along veins. Field checks: examine leaves for necrotic streaks and check for insect vectors. Eco-friendly: organic mulching with green leaves and husks.",
                Map.of(
                        "recordId", "ARECANUT-DISEASE-003",
                        "crop", "Arecanut",
                        "topic", "Yellow Leaf Disease (YLD)",
                        "applicableRegion", "Reported in arecanut areas including Sullia, Puttur, and Chikkamagaluru",
                        "applicabilityScope", "Occurrence is reported in this record; confirm current presence locally.",
                        "sourceOrganization", "Kerala Agricultural University (KAU) / ICAR-CPCRI",
                        "documentTitle", "Arecanut Yellow Leaf Disease, Technical Bulletin 39",
                        "url", "https://cpcri.gov.in/filemgr/webfs/publication/CP2809.pdf",
                        "evidenceStatus", "verified from ICAR-CPCRI / KAU bulletin"
                )
        );

        String prompt = ollamaService.buildRagFarmingPrompt("Arecanut", "Vegetative", "Yellowing leaves with necrotic streaks", List.of(doc));

        // 1. Evidence record details must be retained internally in the evidence context
        assertTrue(prompt.contains("ARECANUT-DISEASE-003"), "Prompt must retain record ID in internal evidence context");
        assertTrue(prompt.contains("Arecanut Yellow Leaf Disease, Technical Bulletin 39"), "Prompt must retain document title in internal evidence context");
        assertTrue(prompt.contains("Kerala Agricultural University (KAU) / ICAR-CPCRI"), "Prompt must retain source organization in internal evidence context");
        assertTrue(prompt.contains("https://cpcri.gov.in/filemgr/webfs/publication/CP2809.pdf"), "Prompt must retain URL in internal evidence context");
        assertTrue(prompt.contains("verified from ICAR-CPCRI / KAU bulletin"), "Prompt must retain evidence status in internal evidence context");
        assertTrue(prompt.contains("Occurrence is reported in this record; confirm current presence locally."),
                "Prompt must retain applicability scope in internal evidence context");
        assertTrue(prompt.contains("Candidatus Phytoplasma"), "Prompt must retain record content");

        // 2. Report constraints must strictly forbid citations, record IDs, evidence status labels, and verification wording
        assertTrue(prompt.contains("DO NOT include any record IDs"),
                "Prompt must instruct model not to include record IDs in the report");
        assertTrue(prompt.contains("DO NOT include source document titles, research organizations"),
                "Prompt must instruct model not to include source organizations or document titles");
        assertTrue(prompt.contains("DO NOT include 'evidence status' labels"),
                "Prompt must instruct model not to include evidence status labels");
        assertTrue(prompt.contains("DO NOT state that advice is or is not 'Karnataka-verified', 'Karnataka-specific', or 'locally validated'"),
                "Prompt must instruct model not to use Karnataka verification wording");
        assertTrue(prompt.contains("DO NOT use internal system phrases such as 'retrieved records'"),
                "Prompt must instruct model not to use internal system phrases");
        assertFalse(prompt.contains("List the records actually used only in Section 7"),
                "Prompt must NOT instruct listing records in Section 7");

        // 3. Section 7 must communicate uncertainty in plain language without citations
        assertTrue(prompt.contains("7. Confidence and limitations"));
        assertTrue(prompt.contains("Communicate uncertainty in plain language about symptoms, image quality, and limits of visual assessment"),
                "Section 7 must communicate uncertainty in plain language");
        assertTrue(prompt.contains("Do NOT expose citations, record IDs, document titles, URLs, source organizations, evidence-status labels, or regional verification phrases"),
                "Section 7 must forbid exposing metadata or verification labels");

        // 4. Must NOT claim that no records were retrieved when records ARE present
        assertFalse(prompt.contains("INSUFFICIENT VERIFIED EVIDENCE FOR THIS QUERY"),
                "Prompt must not claim insufficient evidence when records are provided");

        // 5. Must retain the exact 7 section headings
        assertTrue(prompt.contains("1. Crop and observations"));
        assertTrue(prompt.contains("2. Possible causes"));
        assertTrue(prompt.contains("3. Immediate checks"));
        assertTrue(prompt.contains("4. Eco-friendly next steps"));
        assertTrue(prompt.contains("5. Prevention"));
        assertTrue(prompt.contains("6. When to consult an agricultural expert"));
        assertTrue(prompt.contains("7. Confidence and limitations"));
    }

    @Test
    @DisplayName("No relevant results: Prompt communicates limitations in plain language without saying records were or were not retrieved")
    void testPromptWithNoRelevantResultsCommunicatesLimitationWithoutExposingRetrievalDetails() {
        String prompt = ollamaService.buildRagFarmingPrompt("Pepper", "Vegetative", "Unknown strange symptoms", Collections.emptyList());

        // 1. Must flag lack of relevant evidence internally
        assertTrue(prompt.contains("[INSUFFICIENT VERIFIED EVIDENCE FOR THIS QUERY]"),
                "Must flag absence of relevant records in internal evidence status");

        // 2. Must strictly forbid mentioning retrieval statistics or internal database
        assertTrue(prompt.contains("DO NOT mention that \"0 records were retrieved\" or that \"records were not retrieved\""),
                "Must forbid saying records were or were not retrieved");
        assertFalse(prompt.contains("0 records were retrieved from the knowledge base"),
                "Prompt must not instruct model to state that 0 records were retrieved");

        // 3. Must strictly forbid filling the gap with ungrounded agronomic advice
        assertTrue(prompt.contains("NO UNGROUNDED AGRONOMIC ADVICE"),
                "Must contain explicit heading forbidding ungrounded advice");
        assertTrue(prompt.contains("You MUST NOT fill the knowledge gap with unverified agronomic advice"),
                "Must strictly prohibit filling the gap with unverified advice");
        assertTrue(prompt.contains("Do NOT guess or extrapolate possible causes from general knowledge"),
                "Must prohibit guessing causes from general pre-training knowledge");

        // 4. Must instruct referring to Karnataka KVK / extension experts
        assertTrue(prompt.contains("Recommend consulting a local Krishi Vigyan Kendra (KVK)"),
                "Must instruct referring to Karnataka KVK or extension office");

        // 5. Section 7 in plain language
        assertTrue(prompt.contains("confidence is low due to limited matching evidence"),
                "Must state low confidence in plain language");

        // 6. Must retain the exact 7 section headings
        assertTrue(prompt.contains("1. Crop and observations"));
        assertTrue(prompt.contains("2. Possible causes"));
        assertTrue(prompt.contains("3. Immediate checks"));
        assertTrue(prompt.contains("4. Eco-friendly next steps"));
        assertTrue(prompt.contains("5. Prevention"));
        assertTrue(prompt.contains("6. When to consult an agricultural expert"));
        assertTrue(prompt.contains("7. Confidence and limitations"));
    }

    @Test
    @DisplayName("Cross-crop isolation: Prompt for Arecanut must not include records from Cocoa or Pepper")
    void testPreventCrossCropRecordsInPrompt() {
        Document arecaDoc = new Document(
                "ARECANUT-DISEASE-001",
                "Arecanut Mahali fruit rot details.",
                Map.of(
                        "recordId", "ARECANUT-DISEASE-001",
                        "crop", "Arecanut",
                        "topic", "Fruit Rot",
                        "sourceOrganization", "ICAR-CPCRI",
                        "documentTitle", "Mahali Bulletin",
                        "url", "https://cpcri.gov.in",
                        "evidenceStatus", "verified"
                )
        );

        String prompt = ollamaService.buildRagFarmingPrompt("Arecanut", "Fruiting", "Fruit rot", List.of(arecaDoc));

        // Prompt must contain Arecanut record
        assertTrue(prompt.contains("ARECANUT-DISEASE-001"));
        assertTrue(prompt.contains("Arecanut"));

        // Prompt must NOT contain Cocoa or Pepper record IDs or topics
        assertFalse(prompt.contains("COCOA-"), "Prompt must not contain Cocoa record IDs");
        assertFalse(prompt.contains("PEPPER-"), "Prompt must not contain Pepper record IDs");
        assertFalse(prompt.contains("Black Pod"), "Prompt must not contain Cocoa topics");
        assertFalse(prompt.contains("Quick Wilt"), "Prompt must not contain Pepper topics");
    }

    @Test
    @DisplayName("Prompt must include visual observations and instruct distinguishing them from farmer symptoms")
    void testPromptIncludesAndDistinguishesVisualObservations() {
        Document doc = new Document("ARECANUT-DISEASE-001", "Mahali fruit rot details.",
                Map.of("recordId", "ARECANUT-DISEASE-001", "crop", "Arecanut", "topic", "Fruit Rot"));

        String visualObs = "Visible circular water-soaked lesions on green nut surfaces with white mycelial growth.";
        String farmerSymptoms = "Nuts are rotting and shedding in large numbers.";

        String prompt = ollamaService.buildRagFarmingPrompt("Arecanut", "Fruiting", farmerSymptoms, visualObs, List.of(doc));

        // 1. Both farmer symptoms and visual observations must appear in the prompt
        assertTrue(prompt.contains(farmerSymptoms), "Prompt must include farmer-reported symptoms");
        assertTrue(prompt.contains(visualObs), "Prompt must include Moondream visual observations");

        // 2. Must instruct model to clearly distinguish visual observations from farmer symptoms
        assertTrue(prompt.contains("Clearly distinguish visual observations from farmer-reported symptoms"),
                "Must instruct distinguishing visual observations from farmer symptoms");
        assertTrue(prompt.contains("Treat visual observations as scouting clues, NOT confirmed diagnoses"),
                "Must treat visual observations as unconfirmed clues");

        // 3. Must instruct Section 1 to summarize both
        assertTrue(prompt.contains("Summarize the crop, growth stage, reported symptoms, and image visual observations"),
                "Must instruct Section 1 to summarize both sources");

        // 4. Must preserve the exact 7 sections
        assertTrue(prompt.contains("1. Crop and observations"));
        assertTrue(prompt.contains("2. Possible causes"));
        assertTrue(prompt.contains("3. Immediate checks"));
        assertTrue(prompt.contains("4. Eco-friendly next steps"));
        assertTrue(prompt.contains("5. Prevention"));
        assertTrue(prompt.contains("6. When to consult an agricultural expert"));
        assertTrue(prompt.contains("7. Confidence and limitations"));
    }

    @Test
    @DisplayName("Sanitizer: cleanFarmerFacingAdvice strips accidental metadata labels while preserving prose")
    void testCleanFarmerFacingAdviceStripsLeakedMetadata() {
        String raw = """
                **1. Crop and observations**
                The crop is Cocoa.
                **7. Confidence and limitations**
                A photograph alone cannot confirm a diagnosis. Consult an expert.
                Record ID: [COCOA-DISEASE-001]
                Document Title: Cocoa Diseases
                Source Organization: ICAR-CPCRI
                URL: https://cpcri.gov.in/cocoa
                Evidence Status: Verified
                Label Verification Status: Requires CIB&RC check
                Verification Notes: Field trial observation
                Applicability Scope: Humid cocoa tracts
                [COCOA-DISEASE-001]
                """;

        String cleaned = OllamaService.cleanFarmerFacingAdvice(raw);

        assertTrue(cleaned.contains("1. Crop and observations"));
        assertTrue(cleaned.contains("A photograph alone cannot confirm a diagnosis. Consult an expert."));
        assertFalse(cleaned.contains("Record ID:"));
        assertFalse(cleaned.contains("Document Title:"));
        assertFalse(cleaned.contains("Source Organization:"));
        assertFalse(cleaned.contains("URL:"));
        assertFalse(cleaned.contains("Evidence Status:"));
        assertFalse(cleaned.contains("Label Verification Status:"));
        assertFalse(cleaned.contains("Verification Notes:"));
        assertFalse(cleaned.contains("Applicability Scope:"));
        assertFalse(cleaned.contains("[COCOA-DISEASE-001]"));
    }

    @Test
    @DisplayName("Focused test: Verification notes and label verification status are presented under separate labels in internal evidence prompt")
    void testPromptPresentsVerificationNotesUnderSeparateLabel() {
        Document doc = new Document(
                "TEST-RECORD-001",
                "Record content about disease management.",
                Map.of(
                        "recordId", "TEST-RECORD-001",
                        "crop", "Cocoa",
                        "topic", "Black Pod Rot",
                        "labelVerificationStatus", "Requires CIB&RC label check",
                        "verificationNotes", "Field observations validated in trial plots",
                        "sourceOrganization", "ICAR-CPCRI",
                        "documentTitle", "Cocoa Diseases",
                        "url", "https://cpcri.gov.in",
                        "evidenceStatus", "Documented"
                )
        );

        String prompt = ollamaService.buildRagFarmingPrompt("Cocoa", "Fruiting", "Black pods", List.of(doc));

        assertTrue(prompt.contains("Label Verification Status: Requires CIB&RC label check"),
                "Prompt must present label verification status under 'Label Verification Status' label");
        assertTrue(prompt.contains("Verification Notes: Field observations validated in trial plots"),
                "Prompt must present verification notes under separate 'Verification Notes' label");
    }
}
