package com.fieldwise.farmingassistant.controller;

import com.fieldwise.farmingassistant.model.FarmingChatRequest;
import com.fieldwise.farmingassistant.model.FarmingChatResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Unified diagnostic alias endpoint delegating to the existing text chat and image scan controllers.
 * POST /api/advisory/diagnose
 */
@RestController
@RequestMapping("/api/advisory/diagnose")
public class AdvisoryDiagnoseController {

    private final FarmingChatController chatController;
    private final FarmingScanController scanController;

    public AdvisoryDiagnoseController(FarmingChatController chatController, FarmingScanController scanController) {
        this.chatController = chatController;
        this.scanController = scanController;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<FarmingChatResponse> diagnoseJson(@RequestBody FarmingChatRequest request) {
        return chatController.chat(request);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FarmingChatResponse> diagnoseMultipart(
            @RequestParam("crop") String crop,
            @RequestParam(value = "growthStage", required = false, defaultValue = "Vegetative") String growthStage,
            @RequestParam("symptoms") String symptoms,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) {
        if (image != null && !image.isEmpty() && image.getSize() > 0) {
            return scanController.scan(crop, growthStage, symptoms, image);
        }
        return chatController.chat(new FarmingChatRequest(crop, growthStage, symptoms));
    }
}
