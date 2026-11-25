package com.fieldwise.farmingassistant.rag;

import com.fieldwise.farmingassistant.service.KnowledgeBaseService;
import com.fieldwise.farmingassistant.service.OllamaService.OllamaUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Module 5 — Unit tests for KnowledgeBaseService.
 * Tests crop-filtered retrieval, cross-crop prevention, and error handling with mock VectorStore.
 */
@ExtendWith(MockitoExtension.class)
class KnowledgeBaseServiceTest {

    @Mock
    private VectorStore vectorStore;

    @Mock
    private KnowledgeBaseParser parser;

    private KnowledgeBaseService knowledgeBaseService;

    @BeforeEach
    void setUp() {
        knowledgeBaseService = new KnowledgeBaseService(vectorStore, parser);
    }

    @Test
    @DisplayName("Should retrieve documents strictly matching requested crop with full metadata and sources")
    void testCropFilteredRetrievalWithSources() {
        knowledgeBaseService.setIndexed(true, 42);

        Document docAreca = new Document(
                "ARECANUT-DISEASE-001",
                "Koleroga details and 1% Bordeaux mixture schedule.",
                Map.of(
                        "recordId", "ARECANUT-DISEASE-001",
                        "crop", "Arecanut",
                        "topic", "Fruit Rot / Koleroga / Mahali",
                        "sourceOrganization", "ICAR-CPCRI",
                        "documentTitle", "Koleroga (Mahali) of Arecanut, Extension Folder 17",
                        "url", "https://cpcri.gov.in/filemgr/webfs/publication/ext17.pdf",
                        "evidenceStatus", "verified from ICAR-CPCRI"
                )
        );
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(docAreca));

        List<Document> results = knowledgeBaseService.retrieveEvidence("Arecanut", "Fruiting", "Fruit drop and rotting", 3);

        assertNotNull(results);
        assertEquals(1, results.size());
        Document resultDoc = results.get(0);
        assertEquals("Arecanut", resultDoc.getMetadata().get("crop"));
        assertEquals("ARECANUT-DISEASE-001", resultDoc.getId());
        assertEquals("Koleroga (Mahali) of Arecanut, Extension Folder 17", resultDoc.getMetadata().get("documentTitle"));
        assertEquals("ICAR-CPCRI", resultDoc.getMetadata().get("sourceOrganization"));
        assertEquals("verified from ICAR-CPCRI", resultDoc.getMetadata().get("evidenceStatus"));

        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        SearchRequest request = captor.getValue();
        assertFalse(request.getQuery().contains("Karnataka"), "Search query must not force Karnataka prefix");
        assertTrue(request.getQuery().contains("Arecanut"));
        assertTrue(request.hasFilterExpression(), "SearchRequest must have a crop filter expression");
    }

    @Test
    @DisplayName("Should return empty list cleanly when vector store returns no matching records")
    void testNoRelevantResultsReturnsEmptyList() {
        knowledgeBaseService.setIndexed(true, 42);

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        List<Document> results = knowledgeBaseService.retrieveEvidence("Pepper", "Vegetative", "Alien spaceship symptoms", 3);

        assertNotNull(results, "Results must never be null");
        assertTrue(results.isEmpty(), "Must return an empty list when no relevant records match");
    }

    @Test
    @DisplayName("Should include crop, stage, and symptoms in semantic search query without forced region")
    void testRetrievalQueryIncludesCropStageAndSymptomsWithoutForcedRegion() {
        knowledgeBaseService.setIndexed(true, 42);
        Document arecaDoc = new Document("ARECANUT-DISEASE-001", "Koleroga details", Map.of("crop", "Arecanut"));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(arecaDoc));

        knowledgeBaseService.retrieveEvidence(
                "Arecanut",
                "Fruiting",
                "Nuts are falling",
                3
        );

        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        String query = captor.getValue().getQuery();
        assertFalse(query.contains("Karnataka"), "Search query must not force Karnataka prefix");
        assertTrue(query.contains("Arecanut"));
        assertTrue(query.contains("Fruiting"));
        assertTrue(query.contains("Nuts are falling"));
    }

    @Test
    @DisplayName("Should prevent cross-crop results even if vector store returns mixed documents")
    void testPreventionOfCrossCropResults() {
        knowledgeBaseService.setIndexed(true, 42);

        Document arecaDoc = new Document("ARECANUT-001", "Areca details", Map.of("crop", "Arecanut"));
        Document cocoaDoc = new Document("COCOA-001", "Cocoa details", Map.of("crop", "Cocoa"));
        Document pepperDoc = new Document("PEPPER-001", "Pepper details", Map.of("crop", "Pepper"));

        // Simulate vector store returning mixed results
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(arecaDoc, cocoaDoc, pepperDoc));

        // When retrieving for Arecanut: Cocoa and Pepper must be strictly filtered out
        List<Document> arecaResults = knowledgeBaseService.retrieveEvidence("Arecanut", "Fruiting", "Fruit drop", 3);

        assertEquals(1, arecaResults.size(), "Only Arecanut documents must be retained");
        assertEquals("Arecanut", arecaResults.get(0).getMetadata().get("crop"));
        assertEquals("ARECANUT-001", arecaResults.get(0).getId());

        // When retrieving for Pepper: Arecanut and Cocoa must be strictly filtered out
        List<Document> pepperResults = knowledgeBaseService.retrieveEvidence("Pepper", "Flowering", "Pollination", 3);

        assertEquals(1, pepperResults.size(), "Only Pepper documents must be retained");
        assertEquals("Pepper", pepperResults.get(0).getMetadata().get("crop"));
        assertEquals("PEPPER-001", pepperResults.get(0).getId());
    }

    @Test
    @DisplayName("Should throw OllamaUnavailableException when Ollama embedding indexing failed")
    void testUnavailableEmbeddingThrowsActionableException() {
        knowledgeBaseService.setIndexingError("Ollama connection refused at localhost:11434");

        OllamaUnavailableException ex = assertThrows(OllamaUnavailableException.class, () ->
                knowledgeBaseService.retrieveEvidence("Cocoa", "Flowering", "Pod wilt", 3));

        assertTrue(ex.getMessage().contains("Ollama connection refused"), "Must contain actionable error message");
    }

    @Test
    @DisplayName("Should throw IllegalStateException when unindexed")
    void testUnindexedStoreThrowsException() {
        assertThrows(IllegalStateException.class, () ->
                knowledgeBaseService.retrieveEvidence("Pepper", "Vegetative", "Leaf yellowing", 3));
    }

    @Test
    @DisplayName("Focused test: Runtime discovery requests CSV resources only and never loads TXT files")
    void testRuntimeDiscoveryRequestsOnlyCsvResources() throws Exception {
        org.springframework.core.io.support.ResourcePatternResolver mockResolver =
                mock(org.springframework.core.io.support.ResourcePatternResolver.class);
        when(mockResolver.getResources(KnowledgeBaseService.KB_RESOURCE_PATTERN))
                .thenReturn(new org.springframework.core.io.Resource[0]);

        KnowledgeBaseService serviceWithMockResolver = new KnowledgeBaseService(vectorStore, parser, mockResolver);
        serviceWithMockResolver.indexOnStartup();

        // Must request the CSV pattern
        verify(mockResolver).getResources(KnowledgeBaseService.KB_RESOURCE_PATTERN);
        // Must NEVER request TXT files
        verify(mockResolver, never()).getResources(argThat(p -> p != null && p.contains(".txt")));
    }
}
