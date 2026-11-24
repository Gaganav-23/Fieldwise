package com.fieldwise.farmingassistant.model;

/**
 * Module 3 — Typed request model for the homepage chat advisory.
 */
public record FarmingChatRequest(
        String crop,
        String growthStage,
        String symptoms,
        String district,
        String soilConditions,
        String recentWeather,
        String irrigationDrainage
) {
    public FarmingChatRequest(String crop, String growthStage, String symptoms) {
        this(crop, growthStage, symptoms, null, null, null, null);
    }
}
