package com.fieldwise.farmingassistant.controller;

import com.fieldwise.farmingassistant.service.GeminiAdvisoryService;
import com.fieldwise.farmingassistant.service.GeminiApiException;
import com.fieldwise.farmingassistant.service.GeminiVisionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class FarmingScanControllerTest {

    private MockMvc mockMvc;

    @Mock
    private GeminiVisionService visionService;

    @Mock
    private GeminiAdvisoryService advisoryService;

    @InjectMocks
    private FarmingScanController farmingScanController;

    private static final byte[] VALID_JPEG_BYTES = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 74, 70, 73, 70, 0, 1};
    private static final byte[] VALID_PNG_BYTES = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    private static final byte[] VALID_WEBP_BYTES = new byte[]{'R', 'I', 'F', 'F', 0x20, 0, 0, 0, 'W', 'E', 'B', 'P'};

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(farmingScanController).build();
    }

    @Test
    @DisplayName("Valid JPEG image request reaches mocked vision service and RAG advisory flow")
    void testValidImageRequestReachesVisionAndRag() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "leaves.jpg", "image/jpeg", VALID_JPEG_BYTES);

        String mockObservations = "Visible necrotic dark spots on leaf blade.";
        String mockAdvice = "1. Crop and observations\nReported: yellowing. Visual: necrotic spots.";

        when(visionService.describeImage(any(byte[].class), eq("image/jpeg"), eq("Arecanut"), eq("Vegetative")))
                .thenReturn(mockObservations);
        when(advisoryService.generateFarmingAdvice(eq("Arecanut"), eq("Vegetative"), eq("Yellowing leaf tips"), eq(mockObservations)))
                .thenReturn(mockAdvice);

        mockMvc.perform(multipart("/api/scan")
                        .file(image)
                        .param("crop", "Arecanut")
                        .param("growthStage", "Vegetative")
                        .param("symptoms", "Yellowing leaf tips"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.crop").value("Arecanut"))
                .andExpect(jsonPath("$.growthStage").value("Vegetative"))
                .andExpect(jsonPath("$.response").value(mockAdvice))
                .andExpect(jsonPath("$.sources[0]").value("ICAR-CPCRI Grounded"))
                .andExpect(jsonPath("$.sources[1]").value("Gemini Vision"));

        verify(visionService).describeImage(any(byte[].class), eq("image/jpeg"), eq("Arecanut"), eq("Vegetative"));
        verify(advisoryService).generateFarmingAdvice(eq("Arecanut"), eq("Vegetative"), eq("Yellowing leaf tips"), eq(mockObservations));
    }

    @Test
    @DisplayName("Valid PNG image request is processed cleanly without optional context fields")
    void testValidPngRequestWithoutContext() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "pod.png", "image/png", VALID_PNG_BYTES);

        when(visionService.describeImage(any(byte[].class), eq("image/png"), eq("Cocoa"), eq("Fruiting")))
                .thenReturn("Dark lesions on pod surface.");
        when(advisoryService.generateFarmingAdvice(eq("Cocoa"), eq("Fruiting"), eq("Black spots on pod"), anyString()))
                .thenReturn("Cocoa Advisory Report");

        mockMvc.perform(multipart("/api/scan")
                        .file(image)
                        .param("crop", "Cocoa")
                        .param("growthStage", "Fruiting")
                        .param("symptoms", "Black spots on pod"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.crop").value("Cocoa"));
    }

    @Test
    @DisplayName("Valid WebP image is accepted and processed")
    void testValidWebPAccepted() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "pepper.webp", "image/webp", VALID_WEBP_BYTES);

        when(visionService.describeImage(any(byte[].class), eq("image/webp"), eq("Pepper"), eq("Vegetative")))
                .thenReturn("Yellowing lower vines.");
        when(advisoryService.generateFarmingAdvice(eq("Pepper"), eq("Vegetative"), eq("Drooping leaves"), anyString()))
                .thenReturn("Pepper Advisory Report");

        mockMvc.perform(multipart("/api/scan")
                        .file(image)
                        .param("crop", "Pepper")
                        .param("growthStage", "Vegetative")
                        .param("symptoms", "Drooping leaves"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    @DisplayName("Unsupported media type (e.g. text file or GIF) must be rejected with 400")
    void testUnsupportedMediaTypeRejected() throws Exception {
        MockMultipartFile fakeImage = new MockMultipartFile("image", "fake.jpg", "image/jpeg", "Not a real image file content".getBytes());

        mockMvc.perform(multipart("/api/scan")
                        .file(fakeImage)
                        .param("crop", "Arecanut")
                        .param("growthStage", "Vegetative")
                        .param("symptoms", "Yellowing leaves"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value(containsString("Unsupported image format")));

        verifyNoInteractions(visionService);
        verifyNoInteractions(advisoryService);
    }

    @Test
    @DisplayName("Empty image file must be rejected with 400")
    void testEmptyImageRejected() throws Exception {
        MockMultipartFile emptyFile = new MockMultipartFile("image", "empty.jpg", "image/jpeg", new byte[0]);

        mockMvc.perform(multipart("/api/scan")
                        .file(emptyFile)
                        .param("crop", "Arecanut")
                        .param("growthStage", "Vegetative")
                        .param("symptoms", "Yellowing leaves"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value(containsString("Image file must not be empty")));
    }

    @Test
    @DisplayName("Oversized image file (> 5 MB) must be rejected with 400")
    void testOversizedImageRejected() throws Exception {
        byte[] oversizedBytes = new byte[(int) (5 * 1024 * 1024 + 1)];
        System.arraycopy(VALID_PNG_BYTES, 0, oversizedBytes, 0, VALID_PNG_BYTES.length);

        MockMultipartFile largeImage = new MockMultipartFile("image", "large.png", "image/png", oversizedBytes);

        mockMvc.perform(multipart("/api/scan")
                        .file(largeImage)
                        .param("crop", "Cocoa")
                        .param("growthStage", "Fruiting")
                        .param("symptoms", "Rotting pods"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value(containsString("exceeds the maximum allowed size of 5 MB")));
    }

    @Test
    @DisplayName("Vision service failure returns 503 SERVICE_UNAVAILABLE")
    void testVisionServiceUnavailableReturns503() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "pepper.jpg", "image/jpeg", VALID_JPEG_BYTES);

        when(visionService.describeImage(any(byte[].class), anyString(), anyString(), anyString()))
                .thenThrow(new GeminiApiException(
                        "Gemini API key is missing. Set the GEMINI_API_KEY environment variable and restart the application.",
                        HttpStatus.SERVICE_UNAVAILABLE));

        mockMvc.perform(multipart("/api/scan")
                        .file(image)
                        .param("crop", "Pepper")
                        .param("growthStage", "Flowering")
                        .param("symptoms", "Spike shed"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value(containsString("GEMINI_API_KEY")));
    }

    @Test
    @DisplayName("Vision service rate limit returns 429 TOO_MANY_REQUESTS")
    void testVisionServiceRateLimitReturns429() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "pepper.jpg", "image/jpeg", VALID_JPEG_BYTES);

        when(visionService.describeImage(any(byte[].class), anyString(), anyString(), anyString()))
                .thenThrow(new GeminiApiException(
                        "Gemini API rate limit or quota exceeded (429). Please wait a moment and try again.",
                        HttpStatus.TOO_MANY_REQUESTS));

        mockMvc.perform(multipart("/api/scan")
                        .file(image)
                        .param("crop", "Pepper")
                        .param("growthStage", "Flowering")
                        .param("symptoms", "Spike shed"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value(containsString("429")));
    }

    @Test
    @DisplayName("Invalid crop in scan request returns 400 Bad Request")
    void testInvalidCropInScanReturns400() throws Exception {
        MockMultipartFile image = new MockMultipartFile("image", "tomato.jpg", "image/jpeg", VALID_JPEG_BYTES);

        mockMvc.perform(multipart("/api/scan")
                        .file(image)
                        .param("crop", "Tomato")
                        .param("growthStage", "Vegetative")
                        .param("symptoms", "Yellow spots"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error").value(containsString("Unsupported crop: 'Tomato'")));
    }
}
