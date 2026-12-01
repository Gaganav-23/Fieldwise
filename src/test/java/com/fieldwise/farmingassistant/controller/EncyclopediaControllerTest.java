package com.fieldwise.farmingassistant.controller;

import com.fieldwise.farmingassistant.rag.KnowledgeBaseParser;
import com.fieldwise.farmingassistant.service.KnowledgeBaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class EncyclopediaControllerTest {

    private MockMvc mockMvc;

    @Mock
    private VectorStore vectorStore;

    @BeforeEach
    void setUp() {
        KnowledgeBaseService knowledgeBaseService = new KnowledgeBaseService(
                vectorStore,
                new KnowledgeBaseParser(),
                new PathMatchingResourcePatternResolver()
        );
        EncyclopediaController controller = new EncyclopediaController(knowledgeBaseService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("GET /api/encyclopedia returns all 54 CSV records cleanly without exposing internal IDs, URLs, or file paths")
    void testGetAllRecordsHidesInternalMetadata() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/encyclopedia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(54)))
                .andExpect(jsonPath("$[0].crop").isNotEmpty())
                .andExpect(jsonPath("$[0].category").isNotEmpty())
                .andExpect(jsonPath("$[0].title").isNotEmpty())
                .andExpect(jsonPath("$[0].growthStage").isNotEmpty())
                .andExpect(jsonPath("$[0].sourceOrganization").isNotEmpty())
                .andExpect(jsonPath("$[0].summary").isNotEmpty())
                .andReturn();

        String json = result.getResponse().getContentAsString();
        assertFalse(json.contains("AREC-"), "Must not expose raw Arecanut record IDs");
        assertFalse(json.contains("COCO-"), "Must not expose raw Cocoa record IDs");
        assertFalse(json.contains("PEPR-"), "Must not expose raw Pepper record IDs");
        assertFalse(json.contains("https://"), "Must not expose raw source URLs");
        assertFalse(json.contains("farming-kb"), "Must not expose internal classpath paths");
        assertFalse(json.contains(".csv"), "Must not expose internal CSV filenames");
        assertFalse(json.contains("\"recordId\""), "Must not include recordId JSON field");
        assertFalse(json.contains("\"evidenceStatus\""), "Must not include evidenceStatus JSON field");
        assertFalse(json.contains("\"labelVerificationStatus\""), "Must not include labelVerificationStatus JSON field");
        assertFalse(json.contains("\"verificationNotes\""), "Must not include verificationNotes JSON field");
        assertFalse(json.contains("\"undefined\""), "Must not include literal undefined values");
    }

    @Test
    @DisplayName("GET /api/encyclopedia filters by crop including Black Pepper alias")
    void testFilterByCrop() throws Exception {
        mockMvc.perform(get("/api/encyclopedia").param("crop", "Arecanut"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(21)));

        mockMvc.perform(get("/api/encyclopedia").param("crop", "Cocoa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(18)));

        mockMvc.perform(get("/api/encyclopedia").param("crop", "Black Pepper"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(15)))
                .andExpect(jsonPath("$[0].crop").value("Pepper"));
    }

    @Test
    @DisplayName("GET /api/encyclopedia filters by category across all 5 CSV domains")
    void testFilterByCategory() throws Exception {
        mockMvc.perform(get("/api/encyclopedia").param("category", "Disease"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(27)));

        mockMvc.perform(get("/api/encyclopedia").param("category", "Pest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(9)));

        mockMvc.perform(get("/api/encyclopedia").param("category", "Nutrition"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)));

        mockMvc.perform(get("/api/encyclopedia").param("category", "Irrigation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)));

        mockMvc.perform(get("/api/encyclopedia").param("category", "Cultivation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)));
    }
}
