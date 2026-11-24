package com.fieldwise.farmingassistant.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fieldwise.farmingassistant.model.FarmingChatRequest;
import com.fieldwise.farmingassistant.service.OllamaService;
import com.fieldwise.farmingassistant.service.OllamaService.OllamaUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Module 3 — Focused unit tests for FarmingChatController.
 * Tests valid crops, unsupported crops, invalid/missing fields, and Ollama failure handling.
 * Does NOT depend on a live Ollama server.
 */
@ExtendWith(MockitoExtension.class)
class FarmingChatControllerTest {

    private MockMvc mockMvc;

    @Mock
    private OllamaService ollamaService;

    @InjectMocks
    private FarmingChatController farmingChatController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(farmingChatController).build();
    }

    @Test
    @DisplayName("Should return 200 OK with advice for valid crop Arecanut")
    void testValidCropArecanut() throws Exception {
        String mockAdvice = "1. Crop and observations\nArecanut yellowing.\n2. Possible causes\nNutrient imbalance.";
        when(ollamaService.generateFarmingAdvice(eq("Arecanut"), eq("Vegetative"), eq("Leaves are turning yellow"), eq("")))
                .thenReturn(mockAdvice);

        FarmingChatRequest request = new FarmingChatRequest("Arecanut", "Vegetative", "Leaves are turning yellow");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.crop").value("Arecanut"))
                .andExpect(jsonPath("$.growthStage").value("Vegetative"))
                .andExpect(jsonPath("$.response").value(mockAdvice));
    }

    @Test
    @DisplayName("Should return 200 OK for valid crop Cocoa (case-insensitive)")
    void testValidCropCocoaCaseInsensitive() throws Exception {
        when(ollamaService.generateFarmingAdvice(eq("Cocoa"), anyString(), anyString(), anyString()))
                .thenReturn("Cocoa advice");

        FarmingChatRequest request = new FarmingChatRequest("cocoa", "Fruiting", "Black pods observed");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.crop").value("Cocoa"));
    }

    @Test
    @DisplayName("Should return 200 OK for valid crop Pepper")
    void testValidCropPepper() throws Exception {
        when(ollamaService.generateFarmingAdvice(eq("Pepper"), anyString(), anyString(), anyString()))
                .thenReturn("Pepper advice");

        FarmingChatRequest request = new FarmingChatRequest("Pepper", "Flowering", "Spike shedding observed");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.crop").value("Pepper"));
    }

    @Test
    @DisplayName("Should pass optional Karnataka farm context to the advisory service")
    void testOptionalFarmerContextIsPassedToAdvice() throws Exception {
        String context = "District/taluk: Puttur\nSoil or soil-test details: Laterite soil\nRecent weather: Heavy rain this week";
        when(ollamaService.generateFarmingAdvice(
                eq("Arecanut"), eq("Vegetative"), eq("Leaves are yellow"), eq(context)))
                .thenReturn("Context-aware advice");

        FarmingChatRequest request = new FarmingChatRequest(
                "Arecanut",
                "Vegetative",
                "Leaves are yellow",
                " Puttur ",
                " Laterite soil ",
                " Heavy rain this week ",
                " "
        );

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response").value("Context-aware advice"));
    }

    @Test
    @DisplayName("Should reject oversized optional soil context")
    void testSoilContextExceedsMaximumLength() throws Exception {
        FarmingChatRequest request = new FarmingChatRequest(
                "Arecanut", "Vegetative", "Leaves are yellow", null, "s".repeat(501), null, null);

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Soil conditions exceed maximum length of 500 characters."));
    }

    @Test
    @DisplayName("Should return 400 Bad Request for unsupported crop Tomato")
    void testUnsupportedCropTomato() throws Exception {
        FarmingChatRequest request = new FarmingChatRequest("Tomato", "Vegetative", "Yellow curl leaves");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value("Unsupported crop: 'Tomato'. FieldWise only supports Arecanut, Cocoa, and Black Pepper."));
    }

    @Test
    @DisplayName("Should return 400 Bad Request for unsupported crop Wheat")
    void testUnsupportedCropWheat() throws Exception {
        FarmingChatRequest request = new FarmingChatRequest("Wheat", "Seedling", "Brown spots");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value("Unsupported crop: 'Wheat'. FieldWise only supports Arecanut, Cocoa, and Black Pepper."));
    }

    @Test
    @DisplayName("Should reject bell pepper because Pepper means Black Pepper")
    void testUnsupportedBellPepper() throws Exception {
        FarmingChatRequest request = new FarmingChatRequest("Bell Pepper", "Vegetative", "Leaves have spots");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value("Unsupported crop: 'Bell Pepper'. FieldWise only supports Arecanut, Cocoa, and Black Pepper."));
    }

    @Test
    @DisplayName("Should return 400 Bad Request when crop is blank")
    void testBlankCrop() throws Exception {
        FarmingChatRequest request = new FarmingChatRequest("  ", "Vegetative", "Leaves dropping");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value("Crop must not be blank."));
    }

    @Test
    @DisplayName("Should return 400 Bad Request when growth stage is blank")
    void testBlankGrowthStage() throws Exception {
        FarmingChatRequest request = new FarmingChatRequest("Arecanut", "  ", "Leaves dropping");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value("Growth stage must not be blank."));
    }

    @Test
    @DisplayName("Should return 400 Bad Request when symptoms are blank")
    void testBlankSymptoms() throws Exception {
        FarmingChatRequest request = new FarmingChatRequest("Arecanut", "Vegetative", "   ");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value("Symptoms must not be blank."));
    }

    @Test
    @DisplayName("Should return 400 Bad Request when symptoms exceed maximum length")
    void testSymptomsExceedMaxLength() throws Exception {
        String longSymptoms = "a".repeat(2001);
        FarmingChatRequest request = new FarmingChatRequest("Arecanut", "Vegetative", longSymptoms);

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value("Symptoms exceed maximum length of 2000 characters."));
    }

    @Test
    @DisplayName("Should return 503 Service Unavailable when Ollama is unreachable")
    void testOllamaUnavailable() throws Exception {
        when(ollamaService.generateFarmingAdvice(anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new OllamaUnavailableException("Ollama is not running. Start it with: ollama serve"));

        FarmingChatRequest request = new FarmingChatRequest("Arecanut", "Vegetative", "Leaves are turning yellow");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value("Ollama is not running. Start it with: ollama serve"));
    }
}
