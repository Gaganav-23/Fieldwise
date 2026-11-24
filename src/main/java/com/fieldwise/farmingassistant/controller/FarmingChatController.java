package com.fieldwise.farmingassistant.controller;

import com.fieldwise.farmingassistant.model.FarmingChatRequest;
import com.fieldwise.farmingassistant.model.FarmingChatResponse;
import com.fieldwise.farmingassistant.service.OllamaService;
import com.fieldwise.farmingassistant.service.OllamaService.OllamaUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/**
 * Module 3 — Homepage chat endpoint connecting to Ollama.
 * POST /api/chat
 */
@RestController
@RequestMapping("/api/chat")
public class FarmingChatController {

    private static final Set<String> SUPPORTED_CROPS = Set.of("Arecanut", "Cocoa", "Pepper");
    private static final int MAX_CROP_LENGTH = 50;
    private static final int MAX_STAGE_LENGTH = 50;
    private static final int MAX_SYMPTOMS_LENGTH = 2000;
    private static final int MAX_DISTRICT_LENGTH = 100;
    private static final int MAX_CONTEXT_LENGTH = 500;

    private final OllamaService ollamaService;

    public FarmingChatController(OllamaService ollamaService) {
        this.ollamaService = ollamaService;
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

        String district = trimOptional(request.district());
        String soilConditions = trimOptional(request.soilConditions());
        String recentWeather = trimOptional(request.recentWeather());
        String irrigationDrainage = trimOptional(request.irrigationDrainage());
        if (district.length() > MAX_DISTRICT_LENGTH) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("District/taluk exceeds maximum length of " + MAX_DISTRICT_LENGTH + " characters."));
        }
        if (soilConditions.length() > MAX_CONTEXT_LENGTH) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Soil conditions exceed maximum length of " + MAX_CONTEXT_LENGTH + " characters."));
        }
        if (recentWeather.length() > MAX_CONTEXT_LENGTH) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Recent weather exceeds maximum length of " + MAX_CONTEXT_LENGTH + " characters."));
        }
        if (irrigationDrainage.length() > MAX_CONTEXT_LENGTH) {
            return ResponseEntity.badRequest()
                    .body(FarmingChatResponse.error("Irrigation/drainage details exceed maximum length of " + MAX_CONTEXT_LENGTH + " characters."));
        }

        String farmerContext = buildFarmerContext(district, soilConditions, recentWeather, irrigationDrainage);

        try {
            String advice = ollamaService.generateFarmingAdvice(matchedCrop, growthStage, symptoms, farmerContext);
            return ResponseEntity.ok(FarmingChatResponse.success(matchedCrop, growthStage, advice));
        } catch (OllamaUnavailableException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(FarmingChatResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(FarmingChatResponse.error("Failed to generate farming advice: " + e.getMessage()));
        }
    }

    private static String trimOptional(String value) {
        return value == null ? "" : value.trim();
    }

    private static String buildFarmerContext(
            String district,
            String soilConditions,
            String recentWeather,
            String irrigationDrainage
    ) {
        StringBuilder context = new StringBuilder();
        appendContext(context, "District/taluk", district);
        appendContext(context, "Soil or soil-test details", soilConditions);
        appendContext(context, "Recent weather", recentWeather);
        appendContext(context, "Irrigation/drainage", irrigationDrainage);
        return context.toString();
    }

    private static void appendContext(StringBuilder context, String label, String value) {
        if (!value.isBlank()) {
            if (!context.isEmpty()) {
                context.append('\n');
            }
            context.append(label).append(": ").append(value);
        }
    }
}
