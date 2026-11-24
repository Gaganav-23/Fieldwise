package com.fieldwise.farmingassistant.controller;

import com.fieldwise.farmingassistant.service.OllamaService;
import com.fieldwise.farmingassistant.service.OllamaService.OllamaUnavailableException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Module 1 — Ollama local LLM endpoint.
 * POST /ollama/ask  { "prompt": "your question" }
 *
 * Returns 200 with the model response, or 503 if Ollama is not running.
 */
@RestController
@RequestMapping("/ollama")
public class OllamaController {

    private final OllamaService ollamaService;

    public OllamaController(OllamaService ollamaService) {
        this.ollamaService = ollamaService;
    }

    /**
     * POST /ollama/ask
     * Body: { "prompt": "What causes yellowing in arecanut leaves?" }
     */
    @PostMapping("/ask")
    public ResponseEntity<Map<String, String>> ask(@RequestBody Map<String, String> body) {
        String prompt = body.getOrDefault("prompt", "").trim();

        if (prompt.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "status", "ERROR",
                    "error",  "Request body must include a non-empty 'prompt' field."
            ));
        }

        try {
            String response = ollamaService.ask(prompt);
            return ResponseEntity.ok(Map.of(
                    "status",   "OK",
                    "model",    "llama3.2:3b",
                    "response", response
            ));

        } catch (OllamaUnavailableException e) {
            // 503 Service Unavailable — Ollama not running or unreachable
            return ResponseEntity.status(503).body(Map.of(
                    "status", "OLLAMA_UNAVAILABLE",
                    "error",  e.getMessage()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "status", "ERROR",
                    "error",  e.getMessage()
            ));
        }
    }
}
