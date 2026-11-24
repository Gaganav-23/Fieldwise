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
 * Tests that retrieved evidence, reference handling, empty-result behavior, cross-crop prevention,
 * and Karnataka district awareness are properly enforced in prompts.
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
    @DisplayName("Relevant results: Prompt must include retrieved records, keep references in the final section, and forbid unsupported advice")
    void testPromptWithRelevantResultsPlacesReferencesOnlyInFinalSection() {
        Document doc = new Document(
                "ARECANUT-DISEASE-003",
                "Yellow Leaf Disease (YLD) caused by Candidatus Phytoplasma, transmitted by Proutista moesta and Stephanitis typica. Symptoms: conspicuous yellowing with dark necrotic streaks along veins. Field checks: examine leaves for necrotic streaks and check for insect vectors. Eco-friendly: organic mulching with green leaves and husks.",
                Map.of(
                        "recordId", "ARECANUT-DISEASE-003",
                        "crop", "Arecanut",
                        "topic", "Yellow Leaf Disease (YLD)",
                        "applicableRegion", "Reported in Karnataka arecanut areas including Sullia, Puttur, and Chikkamagaluru",
                        "karnatakaApplicability", "Karnataka occurrence is reported in this record; confirm current presence locally.",
                        "sourceOrganization", "Kerala Agricultural University (KAU) / ICAR-CPCRI",
                        "documentTitle", "Arecanut Yellow Leaf Disease, Technical Bulletin 39",
                        "url", "https://cpcri.gov.in/filemgr/webfs/publication/CP2809.pdf",
                        "evidenceStatus", "verified from ICAR-CPCRI / KAU bulletin"
                )
        );

        String prompt = ollamaService.buildRagFarmingPrompt("Arecanut", "Vegetative", "Yellowing leaves with necrotic streaks", List.of(doc));

        // 1. Evidence record details must be present in prompt
        assertTrue(prompt.contains("ARECANUT-DISEASE-003"), "Prompt must include record ID");
        assertTrue(prompt.contains("Arecanut Yellow Leaf Disease, Technical Bulletin 39"), "Prompt must include document title");
        assertTrue(prompt.contains("Kerala Agricultural University (KAU) / ICAR-CPCRI"), "Prompt must include source organization");
        assertTrue(prompt.contains("https://cpcri.gov.in/filemgr/webfs/publication/CP2809.pdf"), "Prompt must include URL");
        assertTrue(prompt.contains("verified from ICAR-CPCRI / KAU bulletin"), "Prompt must include evidence status");
        assertTrue(prompt.contains("Karnataka occurrence is reported in this record; confirm current presence locally."),
                "Prompt must include Karnataka applicability classification");
        assertTrue(prompt.contains("Candidatus Phytoplasma"), "Prompt must include record content");

        // 2. References belong only in the final section, while evidence still grounds every claim
        assertTrue(prompt.contains("Do not put record IDs or citations inline in Sections 1–6"),
                "Must keep reader-facing references out of the advisory sections");
        assertTrue(prompt.contains("List the records actually used only in Section 7"),
                "Must list references in the final section");
        assertFalse(prompt.contains("Mandatory Inline Citations"),
                "Must not require inline citations");

        // 3. Regional applicability follows the record, not the source organization's home state
        assertTrue(prompt.contains("Do not treat a source organization's home state as proof"),
                "Must distinguish source provenance from local applicability");
        assertTrue(prompt.contains("do not add a blanket disclaimer merely because a source organization is based outside Karnataka"),
                "Must avoid blanket out-of-state caveats");
        assertTrue(prompt.contains("Do NOT invent, assume, or extrapolate unverified diseases, pests, treatments, or chemical dosages"),
                "Must strictly prohibit unsupported advice");

        // 4. Must NOT claim that no records were retrieved when records ARE present
        assertFalse(prompt.contains("NO RELEVANT KNOWLEDGE BASE RECORDS FOUND"),
                "Prompt must not claim no records were found when records are provided");
        assertFalse(prompt.contains("lacks sufficient verified evidence"),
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
    @DisplayName("No relevant results: Prompt must state insufficient evidence and strictly forbid filling gap with uncited agronomic advice")
    void testPromptWithNoRelevantResultsForbidsUncitedAgronomicAdvice() {
        String prompt = ollamaService.buildRagFarmingPrompt("Pepper", "Vegetative", "Unknown strange symptoms", Collections.emptyList());

        // 1. Must flag lack of relevant evidence
        assertTrue(prompt.contains("[NO RELEVANT KNOWLEDGE BASE RECORDS FOUND FOR THIS QUERY]"),
                "Must flag absence of relevant records in knowledge base");
        assertTrue(prompt.contains("lacks sufficient verified evidence"),
                "Must instruct model that knowledge base lacks sufficient verified evidence");

        // 2. Must strictly forbid filling the gap with uncited agronomic advice
        assertTrue(prompt.contains("NO UNCITED AGRONOMIC ADVICE"),
                "Must contain explicit heading forbidding uncited advice");
        assertTrue(prompt.contains("You MUST NOT fill the knowledge gap with uncited agronomic advice"),
                "Must strictly prohibit filling the gap with uncited agronomic advice");
        assertTrue(prompt.contains("Do NOT guess or extrapolate possible causes from general knowledge without retrieved records"),
                "Must prohibit guessing causes from general pre-training knowledge");

        // 3. Must instruct asking for missing details and referring to Karnataka KVK / extension experts
        assertTrue(prompt.contains("Ask the farmer for critical missing details"),
                "Must instruct asking farmer for missing information");
        assertTrue(prompt.contains("Recommend a local Karnataka Krishi Vigyan Kendra (KVK)"),
                "Must instruct referring to Karnataka KVK or extension office");

        // 4. Must instruct that confidence is low/zero
        assertTrue(prompt.contains("0 records were retrieved from the knowledge base, confidence is low/zero"),
                "Must note zero retrieved records and low confidence");
    }

    @Test
    @DisplayName("Prompt must use farmer-reported conditions without presenting them as measured weather or soil data")
    void testPromptUsesOptionalFarmerContextCautiously() {
        String context = "District/taluk: Puttur\nSoil or soil-test details: Laterite soil\nRecent weather: Heavy rain this week";
        String prompt = ollamaService.buildRagFarmingPrompt(
                "Arecanut", "Vegetative", "Leaves are yellow", context, Collections.emptyList());

        assertTrue(prompt.contains(context), "Must include farmer-provided local conditions");
        assertTrue(prompt.contains("Treat all farmer-provided context as observations, not verified sensor, laboratory, or forecast data"),
                "Must not present reported context as measured data");
        assertTrue(prompt.contains("do not infer missing soil or weather values"),
                "Must not guess missing environmental conditions");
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
    @DisplayName("Prompt must preserve unverified caveats and avoid upgrading evidence status")
    void testPromptHandlesUnverifiedEvidence() {
        Document unverifiedDoc = new Document(
                "COCOA-DISEASE-003",
                "Pink disease symptoms draft notes.",
                Map.of(
                        "recordId", "COCOA-DISEASE-003",
                        "crop", "Cocoa",
                        "topic", "Pink Disease",
                        "evidenceStatus", "The symptoms and recommendations in this record remain unverified.",
                        "sourceOrganization", "Tamil Nadu Agricultural University (TNAU)",
                        "documentTitle", "Cocoa Diseases Draft",
                        "url", "No verified source"
                )
        );

        String prompt = ollamaService.buildRagFarmingPrompt("Cocoa", "Flowering", "Pink crust on branch", List.of(unverifiedDoc));

        assertTrue(prompt.contains("The symptoms and recommendations in this record remain unverified."),
                "Must preserve exact unverified evidence status");
        assertTrue(prompt.contains("Do not present an external-region recommendation or a record-marked unverified claim as Karnataka-validated"),
                "Must prevent unverified evidence from being presented as locally validated");
        assertTrue(prompt.contains("An absent or 'not stated' evidence status is not proof of verification"),
                "Must not interpret missing evidence status as verified");
    }

    @Test
    @DisplayName("Prompt must instruct Karnataka regional awareness and asking for missing district")
    void testPromptEnforcesKarnatakaDistrictAwareness() {
        String prompt = ollamaService.buildRagFarmingPrompt("Cocoa", "Vegetative", "Leaves dropping", Collections.emptyList());

        assertTrue(prompt.contains("Karnataka, India"), "Must specify Karnataka context");
        assertTrue(prompt.contains("specific Karnataka district"),
                "Must instruct asking for district if missing and relevant");
        assertTrue(prompt.contains("Black Pepper (Piper nigrum), not bell pepper (Capsicum)"),
                "Must clarify Black Pepper distinction");
    }
}
