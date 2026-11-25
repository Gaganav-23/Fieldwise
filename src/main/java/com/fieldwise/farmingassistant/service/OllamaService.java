package com.fieldwise.farmingassistant.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Module 1 & 5 — Local Ollama chat service with RAG integration.
 * Connects to llama3.2:3b and incorporates retrieved knowledge records.
 */
@Service
public class OllamaService {

    private final ChatClient chatClient;
    private final KnowledgeBaseService knowledgeBaseService;

    @org.springframework.beans.factory.annotation.Autowired
    public OllamaService(OllamaChatModel ollamaChatModel, KnowledgeBaseService knowledgeBaseService) {
        this.chatClient = ChatClient.builder(ollamaChatModel).build();
        this.knowledgeBaseService = knowledgeBaseService;
    }

    // Constructor for testing with mock ChatClient
    public OllamaService(ChatClient chatClient, KnowledgeBaseService knowledgeBaseService) {
        this.chatClient = chatClient;
        this.knowledgeBaseService = knowledgeBaseService;
    }

    /**
     * Send a text prompt to Ollama (llama3.2:3b) and return the response.
     * Preserved as Module 1 smoke-test endpoint.
     */
    public String ask(String prompt) {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Prompt must not be blank.");
        }
        try {
            String response = chatClient
                    .prompt()
                    .user(prompt)
                    .call()
                    .content();
            if (response == null || response.isBlank()) {
                throw new OllamaUnavailableException("Ollama returned an empty response.");
            }
            return response;
        } catch (OllamaUnavailableException e) {
            throw e;
        } catch (Exception e) {
            String message = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            if (message.contains("Connection refused") || message.contains("connect")) {
                throw new OllamaUnavailableException(
                        "Ollama is not running. Start it with: ollama serve", e);
            }
            throw new OllamaUnavailableException(
                    "Ollama request failed: " + message, e);
        }
    }

    /**
     * Module 5 — Generates structured farming advice using RAG.
     * Retrieves crop-specific evidence from the knowledge base and supplies it to the model.
     *
     * @param crop        validated crop (Arecanut, Cocoa, or Pepper)
     * @param growthStage crop growth stage
     * @param symptoms    farmer's described symptoms / question
     * @return model's structured text advisory
     */
    public String generateFarmingAdvice(String crop, String growthStage, String symptoms) {
        return generateFarmingAdvice(crop, growthStage, symptoms, null);
    }

    public String generateFarmingAdvice(
            String crop,
            String growthStage,
            String symptoms,
            String visualObservations
    ) {
        String retrievalQuery = symptoms;
        if (visualObservations != null && !visualObservations.isBlank()) {
            retrievalQuery = symptoms + " " + visualObservations.trim();
        }
        List<Document> evidence = knowledgeBaseService.retrieveEvidence(crop, growthStage, retrievalQuery, 3);
        String prompt = buildRagFarmingPrompt(crop, growthStage, symptoms, visualObservations, evidence);
        String rawResponse = ask(prompt);
        return cleanFarmerFacingAdvice(rawResponse);
    }

    /**
     * Builds the RAG-grounded prompt incorporating retrieved evidence records.
     * Exposed for focused unit testing.
     */
    public String buildRagFarmingPrompt(String crop, String growthStage, String symptoms, List<Document> retrievedDocs) {
        return buildRagFarmingPrompt(crop, growthStage, symptoms, null, retrievedDocs);
    }

    public String buildRagFarmingPrompt(
            String crop,
            String growthStage,
            String symptoms,
            String visualObservations,
            List<Document> retrievedDocs
    ) {
        boolean hasEvidence = retrievedDocs != null && !retrievedDocs.isEmpty();
        String visualContext = visualObservations == null || visualObservations.isBlank()
                ? "None provided (text-only consultation)."
                : visualObservations.trim();

        if (hasEvidence) {
            StringBuilder evidenceBlock = new StringBuilder();
            evidenceBlock.append("INTERNAL EVIDENCE CONTEXT (For internal grounding and safety only — do NOT expose to the farmer):\n");
            for (Document doc : retrievedDocs) {
                String id = doc.getId() != null ? doc.getId() : "UNKNOWN";
                java.util.Map<String, Object> meta = doc.getMetadata() != null ? doc.getMetadata() : java.util.Collections.emptyMap();
                String topic = String.valueOf(meta.getOrDefault("topic", "not stated"));
                String region = String.valueOf(meta.getOrDefault("applicableRegion", "not stated"));
                String applicabilityScope = String.valueOf(meta.getOrDefault("applicabilityScope", "not stated"));
                String sourceOrg = String.valueOf(meta.getOrDefault("sourceOrganization", "not stated"));
                String docTitle = String.valueOf(meta.getOrDefault("documentTitle", "not stated"));
                String url = String.valueOf(meta.getOrDefault("url", "not stated"));
                String evidenceStatus = String.valueOf(meta.getOrDefault("evidenceStatus", "not stated"));
                String labelVerification = String.valueOf(meta.getOrDefault("labelVerificationStatus", "not stated"));
                String verificationNotes = String.valueOf(meta.getOrDefault("verificationNotes", "not stated"));

                evidenceBlock.append("\n=== RECORD [").append(id).append("] ===\n");
                evidenceBlock.append("Record ID: ").append(id).append("\n");
                evidenceBlock.append("Crop: ").append(crop).append("\n");
                evidenceBlock.append("Topic: ").append(topic).append("\n");
                evidenceBlock.append("Applicable Region: ").append(region).append("\n");
                if (!applicabilityScope.equals("not stated")) {
                    evidenceBlock.append("Applicability Scope: ").append(applicabilityScope).append("\n");
                }
                evidenceBlock.append("Source Organization: ").append(sourceOrg).append("\n");
                evidenceBlock.append("Document Title: ").append(docTitle).append("\n");
                evidenceBlock.append("URL: ").append(url).append("\n");
                evidenceBlock.append("Evidence Status: ").append(evidenceStatus).append("\n");
                if (!labelVerification.equals("not stated")) {
                    evidenceBlock.append("Label Verification Status: ").append(labelVerification).append("\n");
                }
                if (!verificationNotes.equals("not stated")) {
                    evidenceBlock.append("Verification Notes: ").append(verificationNotes).append("\n");
                }
                evidenceBlock.append("Record Text:\n").append(doc.getText()).append("\n");
                evidenceBlock.append("=== END RECORD [").append(id).append("] ===\n");
            }

            return """
                You are FieldWise, an AI sustainable farming assistant specializing exclusively in Arecanut, Cocoa, and Black Pepper (Piper nigrum).
                Note: Pepper means Black Pepper (Piper nigrum), not bell pepper (Capsicum).

                Task:
                Provide structured, sustainable agricultural guidance to the farmer strictly grounded in the internal evidence below.

                Farmer-Submitted Inputs:
                - Selected Crop: %s
                - Growth Stage: %s
                - Reported Symptoms / Question: %s

                Image Visual Inspection (from Moondream vision model):
                %s

                %s

                CRITICAL FARMER-FACING PRESENTATION CONSTRAINTS (Strict Negative Constraints):
                1. DO NOT include any record IDs (e.g. [CROP-DISEASE-001] or any other bracketed IDs) anywhere in the report.
                2. DO NOT include source document titles, research organizations, URLs, or citations in any section.
                3. DO NOT include 'evidence status' labels or phrases such as 'verified from', 'ICAR Recommended Practice', or 'Evidence Status'.
                4. DO NOT state that advice is or is not 'Karnataka-verified', 'Karnataka-specific', or 'locally validated'. Do not imply that advice has been locally validated.
                5. DO NOT use internal system phrases such as 'retrieved records', 'knowledge base', 'retrieved evidence', or 'source organization'. Speak directly, respectfully, and naturally to the farmer as an agricultural assistant.

                Strict Grounding & Diagnostic Safety Rules:
                1. Strict Grounding: All diagnoses, causes, field checks, eco-friendly actions, and preventive measures MUST be grounded ONLY in the internal evidence provided above. Do NOT invent, assume, or extrapolate unverified diseases, pests, treatments, or chemical dosages.
                2. Unsupported Recommendations: Use internal evidence and applicability details to avoid presenting unsupported diagnoses, treatments, pesticide rates, or chemical schedules as certain. If a recommendation is not adequately supported by the evidence, do not present it as established advice. Express any necessary caution generally, such as "A photo alone cannot confirm the cause" or "Ask an agricultural expert before treatment."
                3. Visual Interpretation & Ripeness Warning: Clearly distinguish visual observations from farmer-reported symptoms. Treat visual observations as scouting clues, NOT confirmed diagnoses. NEVER describe diseased, discolored, rotting, or shriveled pods/fruits as 'ripe' or 'ready for harvest'. When dark/brown spots or rotting lesions are observed, treat them strictly as potential damage, rotting, or necrotic symptoms.
                4. Section 1 (Crop and observations): Summarize the crop, growth stage, reported symptoms, and image visual observations (if provided), clearly distinguishing what came from the farmer vs. what was observed in the image.
                5. Plant Part Specificity: When an evidence record covers multiple plant parts (such as both pod rot and stem canker), diagnose ONLY the condition matching the affected plant part observed or reported. For example, if symptoms affect only pods/fruits, report only pod rot; do not diagnose stem canker without stem/bark symptoms.
                6. Diagnostic Safety: Present causes as possibilities, not definitive diagnoses. Prioritize supported cultural, mechanical, and biological practices; do not invent chemical recommendations or dosages.
                7. Section 7 (Confidence and limitations): Communicate uncertainty in plain language about symptoms, image quality, and limits of visual assessment. State clearly that visual inspection or symptom description alone cannot confirm a diagnosis and that field conditions may vary. Do NOT expose citations, record IDs, document titles, URLs, source organizations, evidence-status labels, or regional verification phrases.

                You MUST structure your response into the following 7 sections with these exact headings:
                1. Crop and observations
                2. Possible causes
                3. Immediate checks
                4. Eco-friendly next steps
                5. Prevention
                6. When to consult an agricultural expert
                7. Confidence and limitations
                """.formatted(crop, growthStage, symptoms, visualContext, evidenceBlock.toString());
        }

        // Case 2: No relevant records retrieved
        return """
            You are FieldWise, an AI sustainable farming assistant specializing exclusively in Arecanut, Cocoa, and Black Pepper (Piper nigrum).
            Note: Pepper means Black Pepper (Piper nigrum), not bell pepper (Capsicum).

            Task:
            Evaluate the farmer's query when available verified evidence is insufficient to identify the cause.

            Farmer-Submitted Inputs:
            - Selected Crop: %s
            - Growth Stage: %s
            - Reported Symptoms / Question: %s

            Image Visual Inspection (from Moondream vision model):
            %s

            INTERNAL EVIDENCE STATUS:
            [INSUFFICIENT VERIFIED EVIDENCE FOR THIS QUERY]

            CRITICAL FARMER-FACING PRESENTATION CONSTRAINTS (Strict Negative Constraints):
            1. DO NOT mention that "0 records were retrieved" or that "records were not retrieved" or that the "knowledge base" lacks information. Communicate limitations in plain, helpful language without referencing internal records or databases.
            2. DO NOT include any record IDs, source document titles, organizations, URLs, or citations.
            3. DO NOT include 'evidence status' labels or statements about whether information is or is not 'Karnataka-verified', 'Karnataka-specific', or 'locally validated'.
            4. DO NOT use internal phrases like 'retrieved records', 'knowledge base', 'retrieved evidence', or 'source organization'. Speak directly to the farmer.

            Strict Insufficient Evidence Rules:
            1. Insufficient Evidence Notice: You lack sufficient evidence to provide crop-specific diagnoses, causes, or specific agronomic recommendations for these reported symptoms.
            2. NO UNGROUNDED AGRONOMIC ADVICE (Strict Negative Constraint):
               - You MUST NOT fill the knowledge gap with unverified agronomic advice, hypothetical diagnoses, invented diseases or pests, chemical spray recommendations, or unverified treatments.
               - Do NOT guess or extrapolate possible causes from general knowledge without matching verified evidence.
            3. Section-by-Section Instructions for Insufficient Evidence:
               - 1. Crop and observations: State the crop (%s), growth stage (%s), farmer's described symptoms, and any visual observations objectively, noting that observations alone do not confirm a diagnosis.
               - 2. Possible causes: State clearly in plain language that available verified guidance does not provide a reliable match for these specific symptoms and observations. No confirmed diagnosis or definitive cause can be provided without closer examination.
               - 3. Immediate checks: Suggest practical, observable details the farmer can check on the plant and in the field (such as exact plant parts affected, pattern of spread, and watering or drainage conditions).
               - 4. Eco-friendly next steps: Recommend safe, conservative steps: avoid applying unverified chemicals or pesticides, avoid disturbing damaged tissue, and document symptom progression with clear photos.
               - 5. Prevention: State that preventive measures cannot be safely recommended without an accurate identification of the problem.
               - 6. When to consult an agricultural expert: Recommend consulting a local Krishi Vigyan Kendra (KVK), agricultural university, or government agricultural extension office for an on-site assessment.
               - 7. Confidence and limitations: In plain language, state that confidence is low due to limited matching evidence, emphasizing that visual inspection and symptom descriptions alone cannot confirm a diagnosis without laboratory or expert field evaluation.

            You MUST structure your response into the following 7 sections with these exact headings:
            1. Crop and observations
            2. Possible causes
            3. Immediate checks
            4. Eco-friendly next steps
            5. Prevention
            6. When to consult an agricultural expert
            7. Confidence and limitations
            """.formatted(crop, growthStage, symptoms, visualContext, crop, growthStage);
    }

    /**
     * Targeted post-processing enforcement to guarantee no backend metadata leaks into the farmer-facing report,
     * without stripping useful advisory prose.
     */
    public static String cleanFarmerFacingAdvice(String advice) {
        if (advice == null || advice.isBlank()) {
            return advice;
        }
        StringBuilder sb = new StringBuilder();
        String[] lines = advice.split("\r?\n");
        for (String line : lines) {
            String trimmed = line.trim();
            // Only strip lines that are pure metadata labels or standalone bracketed record IDs
            if (trimmed.startsWith("Record ID:")
                    || trimmed.startsWith("Document Title:")
                    || trimmed.startsWith("Source Organization:")
                    || trimmed.startsWith("Evidence Status:")
                    || trimmed.startsWith("Label Verification Status:")
                    || trimmed.startsWith("Verification Notes:")
                    || trimmed.startsWith("Applicability Scope:")
                    || (trimmed.startsWith("URL:") && trimmed.contains("http"))
                    || trimmed.matches("^\\[[A-Z]+-[A-Z]+-\\d+\\]$")) {
                continue;
            }
            sb.append(line).append("\n");
        }
        return sb.toString().stripTrailing();
    }

    // --- Typed exception so callers can distinguish Ollama failures ---
    public static class OllamaUnavailableException extends RuntimeException {
        public OllamaUnavailableException(String message) {
            super(message);
        }
        public OllamaUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
