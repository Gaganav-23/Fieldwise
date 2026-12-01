package com.fieldwise.farmingassistant.service;

import com.fieldwise.farmingassistant.model.EncyclopediaEntry;
import com.fieldwise.farmingassistant.rag.KnowledgeBaseParser;
import com.fieldwise.farmingassistant.rag.KnowledgeRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

/**
 * Knowledge Base Service managing persistent SimpleVectorStore caching,
 * rate-limited cold-cache embedding (respecting Gemini's 15 RPM embedding limit),
 * and crop-filtered retrieval.
 */
@Service
public class KnowledgeBaseService {

    private static final Logger logger = LoggerFactory.getLogger(KnowledgeBaseService.class);

    public static final String KB_RESOURCE_PATTERN = "classpath*:data/farming-kb/**/*.csv";
    public static final String CACHE_JSON_FILENAME = "vector-store.json";
    public static final String CACHE_HASH_FILENAME = "vector-store.sha256";
    public static final String DEFAULT_EMBEDDING_MODEL = "gemini-embedding-2";
    public static final int DEFAULT_EMBEDDING_DIMENSIONS = 768;
    public static final int DEFAULT_EMBEDDING_CHUNK_SIZE = 12;
    public static final long DEFAULT_EMBEDDING_DELAY_MS = 65_000L;
    public static final int DEFAULT_EMBEDDING_MAX_RETRIES = 3;

    @FunctionalInterface
    public interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private final VectorStore vectorStore;
    private final KnowledgeBaseParser parser;
    private final ResourcePatternResolver resourceResolver;
    private final String embeddingApiKey;
    private final String embeddingModelName;
    private final int embeddingDimensions;
    private final Path cacheDir;
    private final int embeddingChunkSize;
    private final long embeddingDelayMs;
    private final int embeddingMaxRetries;
    private final Sleeper sleeper;
    private final boolean enforceApiKeyCheck;

    private boolean indexed = false;
    private int indexedCount = 0;
    private boolean loadedFromCache = false;
    private String indexingError = null;
    private HttpStatus indexingErrorStatus = HttpStatus.SERVICE_UNAVAILABLE;
    private volatile List<KnowledgeRecord> loadedRecords = Collections.emptyList();

    @Autowired
    public KnowledgeBaseService(
            VectorStore vectorStore,
            KnowledgeBaseParser parser,
            @Value("${spring.ai.google.genai.embedding.api-key:${spring.ai.google.genai.api-key:}}") String embeddingApiKey,
            @Value("${spring.ai.google.genai.embedding.text.model:" + DEFAULT_EMBEDDING_MODEL + "}") String embeddingModelName,
            @Value("${spring.ai.google.genai.embedding.text.dimensions:" + DEFAULT_EMBEDDING_DIMENSIONS + "}") int embeddingDimensions,
            @Value("${fieldwise.vectorstore.cache-dir:.fieldwise-cache}") String cacheDirPath,
            @Value("${fieldwise.vectorstore.embedding-chunk-size:" + DEFAULT_EMBEDDING_CHUNK_SIZE + "}") int embeddingChunkSize,
            @Value("${fieldwise.vectorstore.embedding-delay-ms:" + DEFAULT_EMBEDDING_DELAY_MS + "}") long embeddingDelayMs,
            @Value("${fieldwise.vectorstore.embedding-max-retries:" + DEFAULT_EMBEDDING_MAX_RETRIES + "}") int embeddingMaxRetries
    ) {
        this.vectorStore = vectorStore;
        this.parser = parser;
        this.resourceResolver = new PathMatchingResourcePatternResolver();
        this.embeddingApiKey = embeddingApiKey;
        this.embeddingModelName = (embeddingModelName != null && !embeddingModelName.isBlank())
                ? embeddingModelName.trim() : DEFAULT_EMBEDDING_MODEL;
        this.embeddingDimensions = embeddingDimensions;
        this.cacheDir = (cacheDirPath != null && !cacheDirPath.isBlank()) ? Path.of(cacheDirPath.trim()) : null;
        this.embeddingChunkSize = Math.max(1, embeddingChunkSize);
        this.embeddingDelayMs = Math.max(0L, embeddingDelayMs);
        this.embeddingMaxRetries = Math.max(0, embeddingMaxRetries);
        this.sleeper = Thread::sleep;
        this.enforceApiKeyCheck = true;
    }

    // Constructor for unit testing with mock VectorStore (no disk cache, 0ms delay)
    public KnowledgeBaseService(VectorStore vectorStore, KnowledgeBaseParser parser) {
        this(vectorStore, parser, new PathMatchingResourcePatternResolver(), null,
                DEFAULT_EMBEDDING_MODEL, DEFAULT_EMBEDDING_DIMENSIONS,
                DEFAULT_EMBEDDING_CHUNK_SIZE, 0L, DEFAULT_EMBEDDING_MAX_RETRIES, Thread::sleep);
    }

    // Constructor for unit testing with custom ResourcePatternResolver (no disk cache, 0ms delay)
    public KnowledgeBaseService(VectorStore vectorStore, KnowledgeBaseParser parser, ResourcePatternResolver resourceResolver) {
        this(vectorStore, parser, resourceResolver, null,
                DEFAULT_EMBEDDING_MODEL, DEFAULT_EMBEDDING_DIMENSIONS,
                DEFAULT_EMBEDDING_CHUNK_SIZE, 0L, DEFAULT_EMBEDDING_MAX_RETRIES, Thread::sleep);
    }

    // Constructor for unit testing disk caching with custom ResourcePatternResolver and @TempDir (0ms delay)
    public KnowledgeBaseService(
            VectorStore vectorStore,
            KnowledgeBaseParser parser,
            ResourcePatternResolver resourceResolver,
            Path cacheDir,
            String embeddingModelName,
            int embeddingDimensions
    ) {
        this(vectorStore, parser, resourceResolver, cacheDir,
                embeddingModelName, embeddingDimensions,
                DEFAULT_EMBEDDING_CHUNK_SIZE, 0L, DEFAULT_EMBEDDING_MAX_RETRIES, Thread::sleep);
    }

    // Full testing constructor allowing custom chunk size, delay, retries, and Sleeper
    public KnowledgeBaseService(
            VectorStore vectorStore,
            KnowledgeBaseParser parser,
            ResourcePatternResolver resourceResolver,
            Path cacheDir,
            String embeddingModelName,
            int embeddingDimensions,
            int embeddingChunkSize,
            long embeddingDelayMs,
            int embeddingMaxRetries,
            Sleeper sleeper
    ) {
        this.vectorStore = vectorStore;
        this.parser = parser;
        this.resourceResolver = resourceResolver;
        this.embeddingApiKey = "test-api-key";
        this.embeddingModelName = (embeddingModelName != null && !embeddingModelName.isBlank())
                ? embeddingModelName.trim() : DEFAULT_EMBEDDING_MODEL;
        this.embeddingDimensions = embeddingDimensions;
        this.cacheDir = cacheDir;
        this.embeddingChunkSize = Math.max(1, embeddingChunkSize);
        this.embeddingDelayMs = Math.max(0L, embeddingDelayMs);
        this.embeddingMaxRetries = Math.max(0, embeddingMaxRetries);
        this.sleeper = sleeper != null ? sleeper : Thread::sleep;
        this.enforceApiKeyCheck = false;
    }

    /**
     * Indexes the knowledge base once at application startup using only CSV datasets.
     * Uses a SHA-256 fingerprint over all CSV files and the active embedding model to load
     * precomputed vectors from disk without making embedding API calls when unchanged.
     * On cold-cache indexing, embeds in rate-limited chunks (default 12 docs / 65s pause)
     * with retries on 429 / RESOURCE_EXHAUSTED responses to respect Gemini's 15 RPM limit.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void indexOnStartup() {
        try {
            logger.info("Initializing FieldWise knowledge base from classpath (CSV only)...");
            Resource[] rawResources = resourceResolver.getResources(KB_RESOURCE_PATTERN);
            Resource[] sortedResources = sortResourcesDeterministically(rawResources);

            List<KnowledgeRecord> records = parser.parseAll(sortedResources);
            this.loadedRecords = List.copyOf(records);
            List<Document> documents = records.stream()
                    .map(KnowledgeRecord::toDocument)
                    .toList();

            if (vectorStore instanceof SimpleVectorStore simpleVectorStore && cacheDir != null) {
                String fingerprint = computeCorpusFingerprint(sortedResources, embeddingModelName, embeddingDimensions);
                Path cacheFile = cacheDir.resolve(CACHE_JSON_FILENAME);
                Path hashFile = cacheDir.resolve(CACHE_HASH_FILENAME);

                if (tryLoadFromCache(simpleVectorStore, cacheFile, hashFile, fingerprint)) {
                    this.indexed = true;
                    this.indexedCount = documents.size();
                    this.loadedFromCache = true;
                    this.indexingError = null;
                    this.indexingErrorStatus = HttpStatus.SERVICE_UNAVAILABLE;
                    logger.info("Loaded {} cached vector embeddings from {} (0 embedding API calls).",
                            indexedCount, cacheFile.toAbsolutePath());
                    return;
                }

                if (enforceApiKeyCheck) {
                    GeminiApiException.requireApiKeyConfigured(embeddingApiKey);
                }
                embedDocumentsInRateLimitedChunks(documents);
                saveCache(simpleVectorStore, cacheFile, hashFile, fingerprint);
                this.loadedFromCache = false;
            } else {
                if (enforceApiKeyCheck) {
                    GeminiApiException.requireApiKeyConfigured(embeddingApiKey);
                }
                embedDocumentsInRateLimitedChunks(documents);
                this.loadedFromCache = false;
            }

            this.indexed = true;
            this.indexedCount = documents.size();
            this.indexingError = null;
            this.indexingErrorStatus = HttpStatus.SERVICE_UNAVAILABLE;
            logger.info("FieldWise knowledge base successfully indexed ({} records).", indexedCount);
        } catch (Exception e) {
            GeminiApiException translated = GeminiApiException.fromException("Knowledge base embedding", e);
            this.indexed = false;
            this.indexedCount = 0;
            this.loadedFromCache = false;
            this.indexingError = translated.getMessage();
            this.indexingErrorStatus = translated.getStatus();
            logger.error("================================================================================");
            logger.error("FIELDWISE RAG INDEXING FAILED: {}", indexingError);
            logger.error("================================================================================");
        }
    }

    /**
     * Embeds documents in chunks of at most {@code embeddingChunkSize} (default 12) per minute window,
     * pausing {@code embeddingDelayMs} (default 65s) between chunks so Gemini's 15 RPM embedding quota
     * is respected, and retrying individual document embeds up to {@code embeddingMaxRetries} times on 429.
     */
    private void embedDocumentsInRateLimitedChunks(List<Document> documents) {
        int total = documents.size();
        long delaySeconds = Math.max(1L, Math.round(embeddingDelayMs / 1000.0));
        logger.info("Cold-cache indexing: embedding {} records via {} ({} dimensions) in chunks of {} (pause {}s between chunks)...",
                total, embeddingModelName, embeddingDimensions, embeddingChunkSize,
                embeddingDelayMs > 0 ? delaySeconds : 0);

        int embeddedSoFar = 0;
        for (int chunkStart = 0; chunkStart < total; chunkStart += embeddingChunkSize) {
            int chunkEnd = Math.min(chunkStart + embeddingChunkSize, total);
            List<Document> chunk = documents.subList(chunkStart, chunkEnd);

            for (Document doc : chunk) {
                embedSingleDocumentWithRetry(doc, embeddedSoFar + 1, total);
                embeddedSoFar++;
            }

            if (chunkEnd < total) {
                if (embeddingDelayMs > 0) {
                    logger.info("Indexing knowledge base: {}/{} records embedded; waiting {}s to respect 15 RPM Gemini embedding quota...",
                            embeddedSoFar, total, delaySeconds);
                    pauseForRateLimit(embeddingDelayMs);
                } else {
                    logger.info("Indexing knowledge base: {}/{} records embedded (chunk delay skipped: 0ms).",
                            embeddedSoFar, total);
                }
            }
        }
    }

    private void embedSingleDocumentWithRetry(Document doc, int position, int total) {
        long delaySeconds = Math.max(1L, Math.round(embeddingDelayMs / 1000.0));
        int attempt = 0;
        while (true) {
            try {
                vectorStore.add(List.of(doc));
                return;
            } catch (Exception ex) {
                GeminiApiException translated = GeminiApiException.fromException("Knowledge base embedding", ex);
                if (translated.getStatus() == HttpStatus.TOO_MANY_REQUESTS && attempt < embeddingMaxRetries) {
                    attempt++;
                    logger.warn("Gemini embedding rate limit (429 / RESOURCE_EXHAUSTED) at record {}/{} [{}] (retry {}/{}). Waiting {}s before retrying...",
                            position, total, doc.getId(), attempt, embeddingMaxRetries,
                            embeddingDelayMs > 0 ? delaySeconds : 0);
                    if (embeddingDelayMs > 0) {
                        pauseForRateLimit(embeddingDelayMs);
                    }
                    continue;
                }
                throw translated;
            }
        }
    }

    private void pauseForRateLimit(long delayMs) {
        if (delayMs <= 0) {
            return;
        }
        try {
            sleeper.sleep(delayMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new GeminiApiException(
                    "Knowledge base indexing was interrupted while waiting for the Gemini embedding rate-limit window.",
                    HttpStatus.SERVICE_UNAVAILABLE,
                    ie
            );
        }
    }

    private boolean tryLoadFromCache(
            SimpleVectorStore simpleVectorStore,
            Path cacheFile,
            Path hashFile,
            String expectedFingerprint
    ) {
        if (!Files.isRegularFile(cacheFile) || !Files.isRegularFile(hashFile)) {
            return false;
        }
        try {
            String storedFingerprint = Files.readString(hashFile, StandardCharsets.UTF_8).trim();
            if (!expectedFingerprint.equals(storedFingerprint)) {
                logger.info("Knowledge base or embedding model changed (cache fingerprint mismatch). Re-embedding corpus...");
                return false;
            }
            simpleVectorStore.load(cacheFile.toFile());
            return true;
        } catch (Exception e) {
            logger.warn("Failed to load vector store cache from {} ({}). Re-embedding corpus...",
                    cacheFile, e.getMessage());
            return false;
        }
    }

    private void saveCache(
            SimpleVectorStore simpleVectorStore,
            Path cacheFile,
            Path hashFile,
            String fingerprint
    ) throws IOException {
        Files.createDirectories(cacheDir);
        simpleVectorStore.save(cacheFile.toFile());
        Files.writeString(hashFile, fingerprint, StandardCharsets.UTF_8);
        logger.info("Saved vector store cache and fingerprint to {}", cacheDir.toAbsolutePath());
    }

    /**
     * Computes a deterministic SHA-256 fingerprint across the active embedding model configuration
     * and every CSV resource's relative path and raw content.
     */
    public String computeCorpusFingerprint(Resource[] sortedResources, String modelName, int dimensions)
            throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String header = "model=" + modelName + ";dimensions=" + dimensions + "\n";
            digest.update(header.getBytes(StandardCharsets.UTF_8));

            if (sortedResources != null) {
                for (Resource resource : sortedResources) {
                    String key = extractStableResourceKey(resource);
                    digest.update(("RESOURCE:" + key + "\n").getBytes(StandardCharsets.UTF_8));
                    try (InputStream is = resource.getInputStream()) {
                        byte[] buffer = new byte[8192];
                        int bytesRead;
                        while ((bytesRead = is.read(buffer)) != -1) {
                            digest.update(buffer, 0, bytesRead);
                        }
                    }
                    digest.update("\n".getBytes(StandardCharsets.UTF_8));
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    private Resource[] sortResourcesDeterministically(Resource[] resources) {
        if (resources == null || resources.length == 0) {
            return new Resource[0];
        }
        Resource[] copy = Arrays.copyOf(resources, resources.length);
        Arrays.sort(copy, Comparator.comparing(KnowledgeBaseService::extractStableResourceKey));
        return copy;
    }

    private static String extractStableResourceKey(Resource resource) {
        try {
            String uri = resource.getURI().toString();
            int idx = uri.indexOf("farming-kb/");
            if (idx >= 0) {
                return uri.substring(idx);
            }
            return uri;
        } catch (Exception e) {
            return resource.getFilename() != null ? resource.getFilename() : resource.getDescription();
        }
    }

    /**
     * Retrieves relevant evidence documents strictly filtered to the specified crop.
     * Never triggers corpus re-embedding during user requests.
     *
     * @param crop        crop name (Arecanut, Cocoa, or Pepper)
     * @param growthStage growth stage
     * @param symptoms    farmer's described symptoms / question
     * @param topK        number of records to retrieve
     * @return crop-specific relevant documents
     */
    public List<Document> retrieveEvidence(String crop, String growthStage, String symptoms, int topK) {
        if (indexingError != null) {
            throw new GeminiApiException(indexingError, indexingErrorStatus);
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
                    .similarityThreshold(0.2)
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
        } catch (GeminiApiException e) {
            throw e;
        } catch (Exception e) {
            logger.error("Error during similarity search: {}", e.getMessage(), e);
            throw GeminiApiException.fromException("Knowledge base vector search", e);
        }
    }

    /**
     * Returns farmer-safe encyclopedia entries from the loaded CSV corpus without exposing
     * internal record IDs, URLs, document titles, file paths, or verification metadata.
     * Never triggers embedding API calls or modifies .fieldwise-cache.
     */
    public List<EncyclopediaEntry> getEncyclopediaEntries(String cropFilter, String categoryFilter) {
        List<KnowledgeRecord> records = ensureLoadedRecords();
        String normalizedCropFilter = normalizeEncyclopediaCropFilter(cropFilter);
        String normalizedCategoryFilter = normalizeEncyclopediaCategoryFilter(categoryFilter);

        return records.stream()
                .filter(rec -> normalizedCropFilter == null || rec.crop().equalsIgnoreCase(normalizedCropFilter))
                .map(this::toEncyclopediaEntry)
                .filter(entry -> normalizedCategoryFilter == null || entry.category().equalsIgnoreCase(normalizedCategoryFilter))
                .toList();
    }

    private List<KnowledgeRecord> ensureLoadedRecords() {
        List<KnowledgeRecord> current = this.loadedRecords;
        if (current != null && !current.isEmpty()) {
            return current;
        }
        try {
            Resource[] rawResources = resourceResolver.getResources(KB_RESOURCE_PATTERN);
            Resource[] sortedResources = sortResourcesDeterministically(rawResources);
            List<KnowledgeRecord> parsed = List.copyOf(parser.parseAll(sortedResources));
            this.loadedRecords = parsed;
            return parsed;
        } catch (Exception e) {
            logger.error("Failed to load encyclopedia records from CSV corpus: {}", e.getMessage(), e);
            throw new IllegalStateException("Failed to load knowledge base records: " + e.getMessage(), e);
        }
    }

    private EncyclopediaEntry toEncyclopediaEntry(KnowledgeRecord record) {
        java.util.Map<String, Object> meta = record.metadata() != null ? record.metadata() : Collections.emptyMap();
        String rawCategory = metaString(meta, "category");
        String canonicalCategory = canonicalizeCategory(rawCategory);
        String subCategory = rawCategory.isEmpty() ? canonicalCategory : rawCategory;

        String affectedParts = metaString(meta, "affectedParts");
        String peakConditions = metaString(meta, "peakConditions");
        String symptoms = metaString(meta, "symptoms");
        String management = metaString(meta, "management");

        String growthStage = inferCanonicalGrowthStage(peakConditions, affectedParts, record.topic(), canonicalCategory);
        String safeOrg = formatSafeOrganization(record.sourceOrganization(), record.crop());
        String summary = buildEncyclopediaSummary(canonicalCategory, symptoms, management);

        return new EncyclopediaEntry(
                record.crop(),
                canonicalCategory,
                subCategory,
                record.topic(),
                affectedParts,
                peakConditions,
                growthStage,
                safeOrg,
                summary
        );
    }

    private static String metaString(java.util.Map<String, Object> meta, String key) {
        Object val = meta.get(key);
        if (val == null) return "";
        String str = val.toString().trim();
        return "not stated".equalsIgnoreCase(str) ? "" : str;
    }

    private static String normalizeEncyclopediaCropFilter(String cropFilter) {
        if (cropFilter == null || cropFilter.isBlank()) return null;
        String trimmed = cropFilter.trim();
        if (trimmed.equalsIgnoreCase("ALL") || trimmed.equalsIgnoreCase("All Crops")) {
            return null;
        }
        if (trimmed.equalsIgnoreCase("Black Pepper") || trimmed.equalsIgnoreCase("Pepper")) {
            return "Pepper";
        }
        return trimmed;
    }

    private static String normalizeEncyclopediaCategoryFilter(String categoryFilter) {
        if (categoryFilter == null || categoryFilter.isBlank()) return null;
        String trimmed = categoryFilter.trim();
        if (trimmed.equalsIgnoreCase("ALL")) {
            return null;
        }
        return canonicalizeCategory(trimmed);
    }

    private static String canonicalizeCategory(String rawCategory) {
        if (rawCategory == null || rawCategory.isBlank()) {
            return "Disease";
        }
        String lower = rawCategory.trim().toLowerCase();
        if (lower.equals("pest") || lower.equals("pests")) return "Pest";
        if (lower.equals("nutrition") || lower.equals("nutrient")) return "Nutrition";
        if (lower.equals("irrigation")) return "Irrigation";
        if (lower.equals("cultivation")) return "Cultivation";
        if (lower.contains("disease") || lower.contains("disorder") || lower.contains("deficiency")) {
            return "Disease";
        }
        if (lower.contains("pest")) return "Pest";
        if (lower.contains("irrig")) return "Irrigation";
        if (lower.contains("cult")) return "Cultivation";
        return "Disease";
    }

    private static String inferCanonicalGrowthStage(
            String peakConditions,
            String affectedParts,
            String topic,
            String category
    ) {
        String combined = (peakConditions + " " + affectedParts + " " + topic).toLowerCase();
        if (combined.contains("nursery") || combined.contains("seedling") || combined.contains("sprout") || combined.contains("collar rot")) {
            return "Seedling";
        }
        if (combined.contains("post-harvest")) {
            return "Post-harvest";
        }
        if (combined.contains("harvest") || combined.contains("rodent")) {
            return "Harvest";
        }
        if (combined.contains("pod") || combined.contains("nut") || combined.contains("berry")
                || combined.contains("berries") || combined.contains("cherelle") || combined.contains("fruiting")
                || combined.contains("bunch") || combined.contains("spike") || combined.contains("bearing")) {
            return "Fruiting";
        }
        if (combined.contains("flower") || combined.contains("inflorescence") || combined.contains("button")) {
            return "Flowering";
        }
        return "Vegetative";
    }

    private static String formatSafeOrganization(String sourceOrganization, String crop) {
        if (sourceOrganization != null && !sourceOrganization.isBlank() && !"not stated".equalsIgnoreCase(sourceOrganization)) {
            String upper = sourceOrganization.toUpperCase();
            if (upper.contains("CPCRI")) return "ICAR-CPCRI";
            if (upper.contains("IISR")) return "ICAR-IISR";
            if (upper.contains("ICAR")) return "ICAR Plantation Records";
            return sourceOrganization.trim();
        }
        return "Pepper".equalsIgnoreCase(crop) ? "ICAR-IISR" : "ICAR-CPCRI";
    }

    private static String buildEncyclopediaSummary(String category, String symptoms, String management) {
        String cleanSymptoms = symptoms.replace(" | ", " · ").trim();
        String cleanMgmt = management.replace(" | ", " · ").trim();

        if (("Disease".equals(category) || "Pest".equals(category)) && !cleanSymptoms.isEmpty()) {
            return cleanSymptoms;
        }
        if (!cleanSymptoms.isEmpty() && !cleanMgmt.isEmpty()) {
            String combined = cleanSymptoms + " — " + cleanMgmt;
            return combined.length() > 280 ? combined.substring(0, 277) + "..." : combined;
        }
        if (!cleanSymptoms.isEmpty()) {
            return cleanSymptoms;
        }
        return cleanMgmt.length() > 280 ? cleanMgmt.substring(0, 277) + "..." : cleanMgmt;
    }

    // Package-private / testing helper to populate records in unit tests
    public void setLoadedRecordsForTest(List<KnowledgeRecord> records) {
        this.loadedRecords = records != null ? List.copyOf(records) : Collections.emptyList();
    }

    // Getters and testing helpers
    public boolean isIndexed() {
        return indexed;
    }

    public int getIndexedCount() {
        return indexedCount;
    }

    public boolean isLoadedFromCache() {
        return loadedFromCache;
    }

    public String getIndexingError() {
        return indexingError;
    }

    public void setIndexed(boolean indexed, int count) {
        this.indexed = indexed;
        this.indexedCount = count;
        this.indexingError = null;
        this.indexingErrorStatus = HttpStatus.SERVICE_UNAVAILABLE;
    }

    public void setIndexingError(String error) {
        setIndexingError(error, HttpStatus.SERVICE_UNAVAILABLE);
    }

    public void setIndexingError(String error, HttpStatus status) {
        this.indexingError = error;
        this.indexingErrorStatus = status != null ? status : HttpStatus.SERVICE_UNAVAILABLE;
        this.indexed = false;
        this.indexedCount = 0;
        this.loadedFromCache = false;
    }
}
