package com.fieldwise.farmingassistant.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fieldwise.farmingassistant.model.FarmingChatRequest;
import com.fieldwise.farmingassistant.service.GeminiAdvisoryService;
import com.fieldwise.farmingassistant.service.GeminiVisionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdvisoryDiagnoseControllerTest {

    private MockMvc mockMvc;

    @Mock
    private GeminiAdvisoryService advisoryService;

    @Mock
    private GeminiVisionService visionService;

    private static final byte[] VALID_JPEG_BYTES = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 74, 70, 73, 70, 0, 1};
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        FarmingChatController chatController = new FarmingChatController(advisoryService);
        FarmingScanController scanController = new FarmingScanController(visionService, advisoryService);
        AdvisoryDiagnoseController diagnoseController = new AdvisoryDiagnoseController(chatController, scanController);
        mockMvc = MockMvcBuilders.standaloneSetup(diagnoseController).build();
    }

    @Test
    @DisplayName("POST /api/advisory/diagnose JSON delegates to chat flow and returns safe source badge")
    void testDiagnoseJson() throws Exception {
        when(advisoryService.generateFarmingAdvice(eq("Cocoa"), eq("Fruiting"), eq("Black lesions on pods")))
                .thenReturn("1. Crop and observations\nCocoa pod lesions.");

        FarmingChatRequest request = new FarmingChatRequest("Cocoa", "Fruiting", "Black lesions on pods");

        mockMvc.perform(post("/api/advisory/diagnose")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.crop").value("Cocoa"))
                .andExpect(jsonPath("$.sources[0]").value("ICAR-CPCRI Grounded"));
    }

    @Test
    @DisplayName("POST /api/advisory/diagnose multipart with image delegates to scan flow and includes Gemini Vision badge")
    void testDiagnoseMultipartWithImage() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "vine.jpg", "image/jpeg", VALID_JPEG_BYTES);
        when(visionService.describeImage(any(byte[].class), eq("image/jpeg"), eq("Pepper"), eq("Vegetative")))
                .thenReturn("Visible dark water-soaked leaf spots.");
        when(advisoryService.generateFarmingAdvice(eq("Pepper"), eq("Vegetative"), eq("Wilting leaves"), eq("Visible dark water-soaked leaf spots.")))
                .thenReturn("1. Crop and observations\nPepper vine wilting.");

        mockMvc.perform(multipart("/api/advisory/diagnose")
                        .file(image)
                        .param("crop", "Pepper")
                        .param("growthStage", "Vegetative")
                        .param("symptoms", "Wilting leaves"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.crop").value("Pepper"))
                .andExpect(jsonPath("$.sources[0]").value("ICAR-IISR Grounded"))
                .andExpect(jsonPath("$.sources[1]").value("Gemini Vision"));
    }
}
