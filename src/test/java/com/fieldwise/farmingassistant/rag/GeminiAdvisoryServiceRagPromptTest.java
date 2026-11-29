package com.fieldwise.farmingassistant.rag;

import com.fieldwise.farmingassistant.service.GeminiAdvisoryService;
import com.fieldwise.farmingassistant.service.GeminiApiException;
import com.fieldwise.farmingassistant.service.KnowledgeBaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClient.CallResponseSpec;
import org.springframework.ai.chat.client.ChatClient.ChatClientRequestSpec;
import org.springframework.ai.document.Document;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Unit tests for GeminiAdvisoryService RAG prompt generation, metadata sanitization, and API error handling.
 * Does not depend on live Gemini API or network.
 */
@ExtendWith(MockitoExtension.class)
class GeminiAdvisoryServiceRagPromptTest {

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock
    private ChatClientRequestSpec requestSpec;

    @Mock
    private CallResponseSpec callResponseSpec;

    @Mock
    private KnowledgeBaseService knowledgeBaseService;

    private GeminiAdvisoryService advisoryService;

    @BeforeEach
    void setUp() {
        advisoryService = new GeminiAdvisoryService(chatClient, knowledgeBaseService);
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
                        "applicableRegion", "not stated",
                        "applicabilityScope", "Focuses on YLD symptom containment and palm care.",
                        "sourceOrganization", "Kerala Agricultural University (KAU) / ICAR-CPCRI",
                        "documentTitle", "Arecanut Yellow Leaf Disease, Technical Bulletin 39",
                        "url", "https://cpcri.gov.in/filemgr/webfs/publication/CP2809.pdf",
                        "evidenceStatus", "Documented in ICAR-CPCRI extension guidance"
                )
        );

        String prompt = advisoryService.buildRagFarmingPrompt("Arecanut", "Vegetative", "Yellowing leaves with necrotic streaks", List.of(doc));

        assertTrue(prompt.contains("ARECANUT-DISEASE-003"), "Prompt must retain record ID in internal evidence context");
        assertTrue(prompt.contains("Arecanut Yellow Leaf Disease, Technical Bulletin 39"), "Prompt must retain document title in internal evidence context");
        assertTrue(prompt.contains("Kerala Agricultural University (KAU) / ICAR-CPCRI"), "Prompt must retain source organization in internal evidence context");
        assertTrue(prompt.contains("https://cpcri.gov.in/filemgr/webfs/publication/CP2809.pdf"), "Prompt must retain URL in internal evidence context");
        assertTrue(prompt.contains("Documented in ICAR-CPCRI extension guidance"), "Prompt must retain evidence status in internal evidence context");
        assertTrue(prompt.contains("Focuses on YLD symptom containment and palm care."),
                "Prompt must retain applicability scope in internal evidence context");
        assertTrue(prompt.contains("Candidatus Phytoplasma"), "Prompt must retain record content");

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

        assertTrue(prompt.contains("7. Confidence and limitations"));
        assertTrue(prompt.contains("Communicate uncertainty in plain language about symptoms, image quality, and limits of visual assessment"),
                "Section 7 must communicate uncertainty in plain language");
        assertTrue(prompt.contains("Do NOT expose citations, record IDs, document titles, URLs, source organizations, evidence-status labels, or regional verification phrases"),
                "Section 7 must forbid exposing metadata or verification labels");

        assertFalse(prompt.contains("INSUFFICIENT VERIFIED EVIDENCE FOR THIS QUERY"),
                "Prompt must not claim insufficient evidence when records are provided");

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
        String prompt = advisoryService.buildRagFarmingPrompt("Pepper", "Vegetative", "Unknown strange symptoms", Collections.emptyList());

        assertTrue(prompt.contains("[INSUFFICIENT VERIFIED EVIDENCE FOR THIS QUERY]"),
                "Must flag absence of relevant records in internal evidence status");
        assertTrue(prompt.contains("DO NOT mention that \"0 records were retrieved\" or that \"records were not retrieved\""),
                "Must forbid saying records were or were not retrieved");
        assertFalse(prompt.contains("0 records were retrieved from the knowledge base"),
                "Prompt must not instruct model to state that 0 records were retrieved");

        assertTrue(prompt.contains("NO UNGROUNDED AGRONOMIC ADVICE"));
        assertTrue(prompt.contains("You MUST NOT fill the knowledge gap with unverified agronomic advice"));
        assertTrue(prompt.contains("Do NOT guess or extrapolate possible causes from general knowledge"));
        assertTrue(prompt.contains("Recommend consulting a local Krishi Vigyan Kendra (KVK)"));
        assertTrue(prompt.contains("confidence is low due to limited matching evidence"));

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
                        "evidenceStatus", "Documented"
                )
        );

        String prompt = advisoryService.buildRagFarmingPrompt("Arecanut", "Fruiting", "Fruit rot", List.of(arecaDoc));

        assertTrue(prompt.contains("ARECANUT-DISEASE-001"));
        assertTrue(prompt.contains("Arecanut"));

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

        String prompt = advisoryService.buildRagFarmingPrompt("Arecanut", "Fruiting", farmerSymptoms, visualObs, List.of(doc));

        assertTrue(prompt.contains(farmerSymptoms), "Prompt must include farmer-reported symptoms");
        assertTrue(prompt.contains(visualObs), "Prompt must include Gemini visual observations");
        assertTrue(prompt.contains("Image Visual Inspection (from Gemini vision analysis):"));
        assertFalse(prompt.contains("Moondream"), "Prompt must not reference Moondream");

        assertTrue(prompt.contains("Clearly distinguish visual observations from farmer-reported symptoms"));
        assertTrue(prompt.contains("Treat visual observations as scouting clues, NOT confirmed diagnoses"));
        assertTrue(prompt.contains("Summarize the crop, growth stage, reported symptoms, and image visual observations"));

        assertTrue(prompt.contains("1. Crop and observations"));
        assertTrue(prompt.contains("2. Possible causes"));
        assertTrue(prompt.contains("3. Immediate checks"));
        assertTrue(prompt.contains("4. Eco-friendly next steps"));
        assertTrue(prompt.contains("5. Prevention"));
        assertTrue(prompt.contains("6. When to consult an agricultural expert"));
        assertTrue(prompt.contains("7. Confidence and limitations"));
    }

    @Test
    @DisplayName("Sanitizer: cleanFarmerFacingAdvice strips leaked metadata, standalone URLs, and bracketed record IDs")
    void testCleanFarmerFacingAdviceStripsLeakedMetadata() {
        String raw = """
                **1. Crop and observations**
                The crop is Cocoa with dark pod lesions [COCO-001].
                **7. Confidence and limitations**
                A photograph alone cannot confirm a diagnosis. Consult an expert.
                Record ID: [COCOA-DISEASE-001]
                - **Document Title:** Cocoa Diseases
                Source Organization: ICAR-CPCRI
                URL: https://cpcri.gov.in/cocoa
                https://cpcri.gov.in/standalone-url
                Evidence Status: Documented
                Label Verification Status: Requires CIB&RC check
                Verification Notes: Field trial observation
                Applicability Scope: Humid cocoa tracts
                Applicable Region: not stated
                [COCOA-DISEASE-001]
                [AREC-001]
                """;

        String cleaned = GeminiAdvisoryService.cleanFarmerFacingAdvice(raw);

        assertTrue(cleaned.contains("1. Crop and observations"));
        assertTrue(cleaned.contains("The crop is Cocoa with dark pod lesions."));
        assertTrue(cleaned.contains("A photograph alone cannot confirm a diagnosis. Consult an expert."));
        assertFalse(cleaned.contains("Record ID:"));
        assertFalse(cleaned.contains("Document Title:"));
        assertFalse(cleaned.contains("Source Organization:"));
        assertFalse(cleaned.contains("URL:"));
        assertFalse(cleaned.contains("https://cpcri.gov.in"));
        assertFalse(cleaned.contains("Evidence Status:"));
        assertFalse(cleaned.contains("Label Verification Status:"));
        assertFalse(cleaned.contains("Verification Notes:"));
        assertFalse(cleaned.contains("Applicability Scope:"));
        assertFalse(cleaned.contains("Applicable Region:"));
        assertFalse(cleaned.contains("[COCOA-DISEASE-001]"));
        assertFalse(cleaned.contains("[COCO-001]"));
        assertFalse(cleaned.contains("[AREC-001]"));
    }

    @Test
    @DisplayName("Verification notes and label verification status are presented under separate labels in internal evidence prompt")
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

        String prompt = advisoryService.buildRagFarmingPrompt("Cocoa", "Fruiting", "Black pods", List.of(doc));

        assertTrue(prompt.contains("Label Verification Status: Requires CIB&RC label check"));
        assertTrue(prompt.contains("Verification Notes: Field observations validated in trial plots"));
    }

    @Test
    @DisplayName("ask() uses GoogleGenAiChatOptions with temperature 0.3 and sensible maxOutputTokens")
    void testAskUsesGoogleGenAiChatOptions() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.options(any(GoogleGenAiChatOptions.Builder.class))).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("Structured advisory output");

        String response = advisoryService.ask("Test prompt");

        assertEquals("Structured advisory output", response);
        ArgumentCaptor<GoogleGenAiChatOptions.Builder> optionsCaptor =
                ArgumentCaptor.forClass(GoogleGenAiChatOptions.Builder.class);
        verify(requestSpec).options(optionsCaptor.capture());
        GoogleGenAiChatOptions built = optionsCaptor.getValue().build();
        assertEquals(GeminiAdvisoryService.DEFAULT_CHAT_MODEL, built.getModel());
        assertEquals(0.3, built.getTemperature());
        assertEquals(GeminiAdvisoryService.DEFAULT_MAX_OUTPUT_TOKENS, built.getMaxOutputTokens());
    }

    @Test
    @DisplayName("Should throw GeminiApiException (503) when GEMINI_API_KEY is missing")
    void testMissingApiKeyThrowsGeminiApiException() {
        when(chatClientBuilder.build()).thenReturn(chatClient);
        GeminiAdvisoryService strictService = new GeminiAdvisoryService(
                chatClientBuilder, knowledgeBaseService, "", "gemini-3.5-flash-lite", 0.3, 2048);

        GeminiApiException ex = assertThrows(GeminiApiException.class, () ->
                strictService.ask("Test prompt"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("GEMINI_API_KEY"));
        verifyNoInteractions(chatClient);
    }

    @Test
    @DisplayName("Should map 429 quota error to GeminiApiException with TOO_MANY_REQUESTS")
    void testRateLimitErrorTranslated() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.options(any(GoogleGenAiChatOptions.Builder.class))).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenThrow(new RuntimeException("HTTP 429 Too Many Requests: RESOURCE_EXHAUSTED"));

        GeminiApiException ex = assertThrows(GeminiApiException.class, () ->
                advisoryService.ask("Test prompt"));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
        assertTrue(ex.getMessage().contains("429"));
    }
}
