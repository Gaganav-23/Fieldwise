package com.fieldwise.farmingassistant.service;

import com.fieldwise.farmingassistant.rag.KnowledgeBaseParser;
import com.fieldwise.farmingassistant.rag.KnowledgeRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Module 5 — Knowledge Base Service managing in-memory vector store indexing and crop-filtered retrieval.
 */
@Service
public class KnowledgeBaseService {

    private static final Logger logger = LoggerFactory.getLogger(KnowledgeBaseService.class);

    public static final String KB_RESOURCE_PATTERN = "classpath*:data/farming-kb/**/*.csv";

    private final VectorStore vectorStore;
    private final KnowledgeBaseParser parser;
    private final ResourcePatternResolver resourceResolver;

    private boolean indexed = false;
    private int indexedCount = 0;
    private String indexingError = null;

    @org.springframework.beans.factory.annotation.Autowired
    public KnowledgeBaseService(VectorStore vectorStore, KnowledgeBaseParser parser) {
        this.vectorStore = vectorStore;
        this.parser = parser;
        this.resourceResolver = new PathMatchingResourcePatternResolver();
    }

    // Constructor for testing with custom ResourcePatternResolver
    public KnowledgeBaseService(VectorStore vectorStore, KnowledgeBaseParser parser, ResourcePatternResolver resourceResolver) {
        this.vectorStore = vectorStore;
        this.parser = parser;
        this.resourceResolver = resourceResolver;
    }

    /**
     * Indexes the knowledge base once at application startup using only CSV datasets.
     * Runtime discovery strictly searches only for CSV files under data/farming-kb.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void indexOnStartup() {
        try {
            logger.info("Initializing FieldWise knowledge base from classpath (CSV only)...");
            Resource[] resources = resourceResolver.getResources(KB_RESOURCE_PATTERN);
            List<KnowledgeRecord> records = parser.parseAll(resources);

            List<Document> documents = records.stream()
                    .map(KnowledgeRecord::toDocument)
                    .toList();

            logger.info("Indexing {} knowledge documents into in-memory vector store using nomic-embed-text...", documents.size());
            vectorStore.add(documents);
            this.indexed = true;
            this.indexedCount = documents.size();
            this.indexingError = null;
            logger.info("FieldWise knowledge base successfully indexed ({} records).", indexedCount);
        } catch (Exception e) {
            this.indexed = false;
            this.indexedCount = 0;
            this.indexingError = "Ollama embedding service is unavailable or failed to index: " + e.getMessage()
                    + ". Ensure Ollama is running ('ollama serve') and 'nomic-embed-text:latest' is installed ('ollama pull nomic-embed-text:latest').";
            logger.error("================================================================================");
            logger.error("FIELDWISE RAG INDEXING FAILED: {}", indexingError);
            logger.error("================================================================================");
        }
    }

    /**
     * Retrieves relevant evidence documents strictly filtered to the specified crop.
     *
     * @param crop        crop name (Arecanut, Cocoa, or Pepper)
     * @param growthStage growth stage
     * @param symptoms    farmer's described symptoms / question
     * @param topK        number of records to retrieve
     * @return crop-specific relevant documents
     */
    /**
     * Retrieves relevant evidence documents strictly filtered to the specified crop.
     *
     * @param crop        crop name (Arecanut, Cocoa, or Pepper)
     * @param growthStage growth stage
     * @param symptoms    farmer's described symptoms / question
     * @param topK        number of records to retrieve
     * @return crop-specific relevant documents
     */
    public List<Document> retrieveEvidence(String crop, String growthStage, String symptoms, int topK) {
        if (indexingError != null) {
            throw new OllamaService.OllamaUnavailableException(indexingError);
        }
        if (!indexed || indexedCount == 0) {
            throw new IllegalStateException("Knowledge base has not been indexed yet.");
        }

        String query = String.join(" ", crop, growthStage, symptoms).trim();

        try {
            Filter.Expression cropFilter = new FilterExpressionBuilder().eq("crop", crop).build();
            SearchRequest searchRequest = SearchRequest.builder()
                    .query(query)
                    .topK(topK)
                    .similarityThreshold(0.2) // filter out completely irrelevant matches
                    .filterExpression(cropFilter)
                    .build();

            List<Document> rawResults = vectorStore.similaritySearch(searchRequest);
            if (rawResults == null || rawResults.isEmpty()) {
                return Collections.emptyList();
            }

            // Defensive secondary filter: strictly guarantee no cross-crop documents are returned
            return rawResults.stream()
                    .filter(doc -> {
                        if (doc == null || doc.getMetadata() == null) return false;
                        Object docCrop = doc.getMetadata().get("crop");
                        return docCrop != null && docCrop.toString().equalsIgnoreCase(crop);
                    })
                    .toList();
        } catch (Exception e) {
            logger.error("Error during similarity search: {}", e.getMessage(), e);
            throw new RuntimeException("Vector search failed: " + e.getMessage(), e);
        }
    }

    // Package-private setters and getters for testing
    public boolean isIndexed() {
        return indexed;
    }

    public int getIndexedCount() {
        return indexedCount;
    }

    public String getIndexingError() {
        return indexingError;
    }

    public void setIndexed(boolean indexed, int count) {
        this.indexed = indexed;
        this.indexedCount = count;
        this.indexingError = null;
    }

    public void setIndexingError(String error) {
        this.indexingError = error;
        this.indexed = false;
        this.indexedCount = 0;
    }
}
