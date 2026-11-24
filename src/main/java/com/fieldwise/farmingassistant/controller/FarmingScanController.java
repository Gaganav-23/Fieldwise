package com.fieldwise.farmingassistant.controller;

import com.fieldwise.farmingassistant.model.FarmingChatResponse;
import com.fieldwise.farmingassistant.service.OllamaService;
import com.fieldwise.farmingassistant.service.OllamaService.OllamaUnavailableException;
import com.fieldwise.farmingassistant.service.OllamaVisionService;
import com.fieldwise.farmingassistant.util.ImageFormatValidator;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Set;

/**
 * Module 6 — Crop Image Scanning endpoint connecting Moondream vision model to the RAG advisory flow.
 * POST /api/scan
 */
@RestController
@RequestMapping("/api/scan")
public class FarmingScanController {

    public static final Set<String> SUPPORTED_CROPS = Set.of("Arecanut", "Cocoa", "Pepper");
    public static final int MAX_CROP_LENGTH = 50;
    public static final int MAX_STAGE_LENGTH = 50;
    public static final int MAX_SYMPTOMS_LENGTH = 2000;
    public static final long MAX_IMAGE_SIZE_BYTES = ImageFormatValidator.MAX_IMAGE_SIZE_BYTES;

    private final OllamaVisionService visionService;
    private final OllamaService ollamaService;

    public FarmingScanController(OllamaVisionService visionService, OllamaService ollamaService) {
        this.visionService = visionService;
        this.ollamaService = ollamaService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FarmingChatResponse> scan(
            @RequestParam("crop") String cropParam,
            @RequestParam("growthStage") String growthStageParam,
            @RequestParam("symptoms") String symptomsParam,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) {
        // Validate crop
        String crop = cropParam != null ? cropParam.trim() : "";
        if (crop.isBlank()) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error("Crop must not be blank."));
        }
        if (crop.length() > MAX_CROP_LENGTH) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error(
                    "Crop name exceeds maximum length of " + MAX_CROP_LENGTH + " characters."));
        }
        String matchedCrop = SUPPORTED_CROPS.stream()
                .filter(sc -> sc.equalsIgnoreCase(crop))
                .findFirst()
                .orElse(null);
        if (matchedCrop == null) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error(
                    "Unsupported crop: '" + crop + "'. FieldWise only supports Arecanut, Cocoa, and Black Pepper."));
        }

        // Validate growth stage
        String growthStage = growthStageParam != null ? growthStageParam.trim() : "";
        if (growthStage.isBlank()) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error("Growth stage must not be blank."));
        }
        if (growthStage.length() > MAX_STAGE_LENGTH) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error(
                    "Growth stage exceeds maximum length of " + MAX_STAGE_LENGTH + " characters."));
        }

        // Validate symptoms
        String symptoms = symptomsParam != null ? symptomsParam.trim() : "";
        if (symptoms.isBlank()) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error("Symptoms must not be blank."));
        }
        if (symptoms.length() > MAX_SYMPTOMS_LENGTH) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error(
                    "Symptoms exceed maximum length of " + MAX_SYMPTOMS_LENGTH + " characters."));
        }

        // Validate image file
        if (image == null || image.isEmpty() || image.getSize() == 0) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error("Image file must not be empty."));
        }
        if (image.getSize() > MAX_IMAGE_SIZE_BYTES) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error(
                    "Image file exceeds the maximum allowed size of 5 MB."));
        }

        byte[] imageBytes;
        try {
            imageBytes = image.getBytes();
        } catch (IOException e) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error("Failed to read image upload."));
        }

        if (imageBytes.length == 0) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error("Image file must not be empty."));
        }

        String mimeType = ImageFormatValidator.detectMimeType(imageBytes);
        if (mimeType == null) {
            return ResponseEntity.badRequest().body(FarmingChatResponse.error(
                    "Unsupported image format. FieldWise only accepts JPEG, PNG, and WebP images."));
        }

        // Step 1: Vision analysis via Moondream
        String visualObservations;
        try {
            visualObservations = visionService.describeImage(imageBytes, mimeType, matchedCrop, growthStage);
        } catch (OllamaUnavailableException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(FarmingChatResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(FarmingChatResponse.error("Vision analysis failed: " + e.getMessage()));
        }

        // Step 2: Feed visual observations + symptoms through existing RAG advisory flow
        try {
            String advice = ollamaService.generateFarmingAdvice(matchedCrop, growthStage, symptoms, visualObservations);
            return ResponseEntity.ok(FarmingChatResponse.success(matchedCrop, growthStage, advice));
        } catch (OllamaUnavailableException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(FarmingChatResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(FarmingChatResponse.error("Failed to generate farming advice: " + e.getMessage()));
        }
    }
}
