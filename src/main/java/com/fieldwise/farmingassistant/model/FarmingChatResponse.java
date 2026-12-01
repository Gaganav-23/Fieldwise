package com.fieldwise.farmingassistant.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Typed response model for the homepage chat and image-scan advisories.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FarmingChatResponse(
        String status,
        String crop,
        String growthStage,
        String response,
        String error,
        List<String> sources
) {
    public FarmingChatResponse(String status, String crop, String growthStage, String response, String error) {
        this(status, crop, growthStage, response, error, null);
    }

    public static FarmingChatResponse success(String crop, String growthStage, String response) {
        return new FarmingChatResponse("SUCCESS", crop, growthStage, response, null, null);
    }

    public static FarmingChatResponse success(String crop, String growthStage, String response, List<String> sources) {
        return new FarmingChatResponse("SUCCESS", crop, growthStage, response, null, sources);
    }

    public static FarmingChatResponse error(String errorMessage) {
        return new FarmingChatResponse("ERROR", null, null, null, errorMessage, null);
    }
}
