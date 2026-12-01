package com.fieldwise.farmingassistant.controller;

import com.fieldwise.farmingassistant.model.EncyclopediaEntry;
import com.fieldwise.farmingassistant.service.KnowledgeBaseService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Serves farmer-safe encyclopedia records loaded from the FieldWise CSV knowledge base.
 * GET /api/encyclopedia?crop=ALL&category=ALL
 */
@RestController
@RequestMapping("/api/encyclopedia")
public class EncyclopediaController {

    private final KnowledgeBaseService knowledgeBaseService;

    public EncyclopediaController(KnowledgeBaseService knowledgeBaseService) {
        this.knowledgeBaseService = knowledgeBaseService;
    }

    @GetMapping
    public ResponseEntity<List<EncyclopediaEntry>> list(
            @RequestParam(value = "crop", required = false, defaultValue = "ALL") String crop,
            @RequestParam(value = "category", required = false, defaultValue = "ALL") String category
    ) {
        List<EncyclopediaEntry> entries = knowledgeBaseService.getEncyclopediaEntries(crop, category);
        return ResponseEntity.ok(entries);
    }
}
