package com.fieldwise.farmingassistant.model;

/**
 * Module 3 — Typed response model for the homepage chat advisory.
 */
public record FarmingChatResponse(
        String status,
        String crop,
        String growthStage,
        String response,
        String error
) {
    public static FarmingChatResponse success(String crop, String growthStage, String response) {
        return new FarmingChatResponse("SUCCESS", crop, growthStage, response, null);
    }

    public static FarmingChatResponse error(String errorMessage) {
        return new FarmingChatResponse("ERROR", null, null, null, errorMessage);
    }
}
