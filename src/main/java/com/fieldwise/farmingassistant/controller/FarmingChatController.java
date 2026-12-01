package com.fieldwise.farmingassistant.controller;

import com.fieldwise.farmingassistant.model.FarmingChatRequest;
import com.fieldwise.farmingassistant.model.FarmingChatResponse;
import com.fieldwise.farmingassistant.service.GeminiAdvisoryService;
import com.fieldwise.farmingassistant.service.GeminiApiException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Homepage chat endpoint connecting to Google Gemini with crop-filtered RAG.
 * POST /api/chat
 */
@RestController
@RequestMapping("/api/chat")
public class FarmingChatController {

    private static final Set<String> SUPPORTED_CROPS = Set.of("Arecanut", "Cocoa", "Pepper");
    private static final int MAX_CROP_LENGTH = 50;
    private static final int MAX_STAGE_LENGTH = 50;
    private static final int MAX_SYMPTOMS_LENGTH = 2000;

    private final GeminiAdvisoryService advisoryService;

    public FarmingChatController(GeminiAdvisoryService advisoryService) {
        this.advisoryService = advisoryService;
    }

    @PostMapping
    public ResponseEntity<FarmingChatResponse> chat(@RequestBody FarmingChatRequest request) {
        if (request == null) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Request body must not be null."));
        }

        // Validate crop
        String crop = request.crop() != null ? request.crop().trim() : "";
        if (crop.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Crop must not be blank."));
        }
        if (crop.length() > MAX_CROP_LENGTH) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Crop name exceeds maximum length of " + MAX_CROP_LENGTH + " characters."));
        }

        // Pepper is the internal crop value for Black Pepper (Piper nigrum).
        // Validate supported crops case-insensitively.
        String matchedCrop = SUPPORTED_CROPS.stream()
                .filter(sc -> sc.equalsIgnoreCase(crop))
                .findFirst()
                .orElse(null);

        if (matchedCrop == null) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error(
                    "Unsupported crop: '" + crop + "'. FieldWise only supports Arecanut, Cocoa, and Black Pepper."
            ));
        }

        // Validate growth stage
        String growthStage = request.growthStage() != null ? request.growthStage().trim() : "";
        if (growthStage.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Growth stage must not be blank."));
        }
        if (growthStage.length() > MAX_STAGE_LENGTH) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Growth stage exceeds maximum length of " + MAX_STAGE_LENGTH + " characters."));
        }

        // Validate symptoms
        String symptoms = request.symptoms() != null ? request.symptoms().trim() : "";
        if (symptoms.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Symptoms must not be blank."));
        }
        if (symptoms.length() > MAX_SYMPTOMS_LENGTH) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Symptoms exceed maximum length of " + MAX_SYMPTOMS_LENGTH + " characters."));
        }

        try {
            String advice = advisoryService.generateFarmingAdvice(matchedCrop, growthStage, symptoms);
            List<String> sources = buildSafeSources(matchedCrop, false);
            return ResponseEntity.ok(FarmingChatResponse.success(matchedCrop, growthStage, advice, sources));
        } catch (GeminiApiException e) {
            return ResponseEntity.status(e.getStatus())
                    .body(FarmingChatResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(FarmingChatResponse.error("Failed to generate farming advice: " + e.getMessage()));
        }
    }

    public static List<String> buildSafeSources(String matchedCrop, boolean includeVision) {
        String orgBadge = "Pepper".equalsIgnoreCase(matchedCrop)
                ? "ICAR-IISR Grounded"
                : "ICAR-CPCRI Grounded";
        return includeVision
                ? List.of(orgBadge, "Gemini Vision")
                : List.of(orgBadge);
    }
}
