package com.fieldwise.farmingassistant.controller;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Setup verification only — confirms Gemini API key and Spring AI 2.0.0 are working.
 * Remove or disable this controller after verification is complete.
 */
@RestController
@RequestMapping("/setup")
public class GeminiVerificationController {

    private final ChatClient chatClient;

    public GeminiVerificationController(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    /**
     * GET /setup/verify
     * Sends a minimal prompt to Gemini and returns its raw response.
     * Fails clearly if API key is missing, invalid, or network/model fails.
     */
    @GetMapping("/verify")
    public ResponseEntity<Map<String, String>> verify() {
        try {
            String response = chatClient
                    .prompt()
                    .user("Reply with exactly: Gemini setup successful")
                    .call()
                    .content();

            boolean passed = response != null && response.contains("Gemini setup successful");

            return ResponseEntity.ok(Map.of(
                    "status",   passed ? "PASS" : "UNEXPECTED_RESPONSE",
                    "response", response != null ? response : "(null)"
            ));

        } catch (Exception ex) {
            Throwable cause = ex;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }

            return ResponseEntity.internalServerError().body(Map.of(
                    "status", "FAIL",
                    "error", cause.getClass().getSimpleName() + ": " + cause.getMessage()
            ));
        }
    }
}
