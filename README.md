# FieldWise

FieldWise is an AI-assisted agricultural advisory web application for **Arecanut, Cocoa, and Black Pepper**. It combines text queries and crop/leaf image scanning with Google Gemini multimodal vision and retrieval-augmented generation (RAG) to produce structured, evidence-grounded advice.

## Features

- Text-based agricultural consultations (`POST /api/chat`) and crop/leaf image scanning (`POST /api/scan`), plus a unified diagnostic endpoint (`POST /api/advisory/diagnose`)
- Two-stage visual-to-RAG prompt chaining using Google Gemini (`gemini-3.5-flash-lite`) with prompt-injection resistance inside images and necrosis-vs.-ripeness safety rules
- Structured seven-section advisory reports rendered via a DOM-safe Markdown renderer
- Farmer-safe Disease Library & Crop Guide (`GET /api/encyclopedia`) with plain-language crop overviews, crop/category filters, live keyword search, and one-click Crop Doctor handoff
- Safe source grounding badges (`ICAR-CPCRI Grounded`, `ICAR-IISR Grounded`, `Gemini Vision`) without exposing internal record IDs, URLs, file paths, or citations
- Crop-specific retrieval over a disk-cached Spring AI `SimpleVectorStore` (`.fieldwise-cache/`) with SHA-256 corpus/model fingerprinting and 15 RPM rate-limited cold-cache indexing
- CSV-only runtime knowledge base covering diseases, cultivation, pests, nutrition, and irrigation across Arecanut, Cocoa, and Black Pepper
- Defensive cross-crop filtering, insufficient-evidence abstention, plant-part specificity, and deterministic regex post-processing (`cleanFarmerFacingAdvice`)
- JPEG, PNG, and WebP in-memory magic-byte image validation with a 5 MB upload limit
- Botanical editorial single-page interface built with Thymeleaf, custom CSS, and vanilla JavaScript

## Technology Stack

- Java 21
- Spring Boot 4.1.2
- Spring AI 2.0.0 (Google GenAI Chat & Text Embeddings)
- `gemini-3.5-flash-lite` chat and multimodal vision model
- `gemini-embedding-2` (768 dimensions) text embedding model
- Apache Commons CSV 1.12.0
- Spring AI `SimpleVectorStore` with local JSON + SHA-256 disk cache
- Thymeleaf
- HTML, CSS, and JavaScript
- Maven
- JUnit 5 and Mockito

## Supported Crops

- Arecanut
- Cocoa
- Black Pepper (`Pepper` in API requests)

## Knowledge Base

The runtime knowledge base contains 15 CSV resources and 54 records:

| Crop | Diseases | Cultivation | Pests | Nutrition | Irrigation |
|---|---:|---:|---:|---:|---:|
| Arecanut | 11 | 2 | 4 | 2 | 2 |
| Cocoa | 9 | 2 | 3 | 2 | 2 |
| Black Pepper | 7 | 2 | 2 | 2 | 2 |

The Commons CSV parser supports RFC 4180-style quoted fields, embedded commas, multiline values, header-based field mapping, pipe-separated guidance, malformed-row detection, and duplicate record-ID validation.

## How It Works

```text
Web browser
  -> Thymeleaf interface
  -> Spring Boot REST controller
  -> Text query or image upload
  -> Gemini multimodal visual inspection, if an image is supplied
  -> CSV knowledge-base indexing (persisted to .fieldwise-cache via SHA-256 fingerprint)
  -> Crop-filtered vector similarity search
  -> Gemini advisory generation (Case 1 Grounded / Case 2 Insufficient Evidence)
  -> Deterministic post-processing sanitization (cleanFarmerFacingAdvice)
  -> Seven-section farmer-facing report + safe grounding badges
```

Knowledge records are embedded into a Spring AI `SimpleVectorStore` at application startup and persisted locally under `.fieldwise-cache/` (`vector-store.json` + `vector-store.sha256`). On the very first cold boot (or whenever CSV files or the embedding model change), `KnowledgeBaseService` embeds records in rate-limited chunks of 12 with a 65-second pause between chunks (~4 minutes total) and 429 retry handling to respect Gemini's 15 RPM embedding quota. All subsequent restarts with unchanged CSVs and embedding model load directly from disk in under a second with zero embedding API calls. Retrieval is filtered by the selected crop, and a secondary check prevents cross-crop documents from reaching the advisory model.

## API Endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/` | Render the web application |
| `GET` | `/api/encyclopedia` | Filter and list farmer-safe knowledge base records (`crop`, `category`) |
| `POST` | `/api/chat` | Submit a text-based farming query |
| `POST` | `/api/scan` | Submit a crop query with an image |
| `POST` | `/api/advisory/diagnose` | Unified JSON/multipart diagnostic endpoint delegating to chat or scan |
| `GET` | `/setup/verify` | Verify the Gemini API setup |

### Text chat request

```json
{
  "crop": "Cocoa",
  "growthStage": "Fruiting",
  "symptoms": "Brown lesions are spreading across the pod."
}
```

### Image scan request

`POST /api/scan` uses multipart form data:

- `crop`
- `growthStage`
- `symptoms`
- `image`

### Unified diagnose & encyclopedia endpoints

- `POST /api/advisory/diagnose` accepts either `application/json` (delegating to `/api/chat`) or `multipart/form-data` (delegating to `/api/scan` when an image is attached).
- `GET /api/encyclopedia?crop=ALL&category=ALL` returns farmer-safe `EncyclopediaEntry` records filtered by crop (`ALL`, `Arecanut`, `Cocoa`, `Black Pepper`) and category (`ALL`, `Disease`, `Pest`, `Nutrition`, `Irrigation`, `Cultivation`).

## Run the Application

### Prerequisites

- Java 21
- Google Gemini API key (`GEMINI_API_KEY`)
- Maven Wrapper

Set your Gemini API key and start the application:

```powershell
$env:GEMINI_API_KEY="your-gemini-api-key"
.\mvnw.cmd spring-boot:run
```

Open:

```text
http://localhost:8080
```

## Test & Prompt Evaluation

Run the complete Maven test suite (84 JUnit 5 & Mockito unit/MockMvc tests):

```powershell
.\mvnw.cmd test
```

The automated test suite covers CSV parsing and metadata mapping, CSV-only corpus discovery, `SimpleVectorStore` disk caching and SHA-256 invalidation, 15 RPM rate-limited chunking and 429 retries, crop-filtered retrieval, chat/scan/unified-diagnose/encyclopedia controllers, vision safety prompts, image magic-byte validation, Case 1/Case 2 RAG prompts, post-processing sanitization, and application startup indexing.

### Prompt Engineering Benchmark (`eval/`)

FieldWise also includes a reproducible 30-query benchmark (`eval/test-queries.json`) and evaluation harness (`eval/evaluate-prompts.mjs`) comparing four prompt iterations (`P1` zero-shot baseline → `P4` final Gemini RAG + deterministic sanitizer) on `gemini-3.5-flash-lite`. Inspect or re-score saved results without additional API calls:

```powershell
node eval/evaluate-prompts.mjs --rescore
```

Summary tables and per-query results are saved in `eval/results/eval-summary.md`, and generated IEEE report figures and draft documentation live under `docs/`.

## Safety and Limitations

FieldWise is a decision-support application, not a replacement for an agricultural professional. Its prompts and response filtering:

- Present possible causes rather than confirmed diagnoses
- Avoid unsupported pesticide doses or chemical schedules
- Do not expose internal record IDs, URLs, or source citations
- Distinguish visual observations from farmer-reported symptoms
- Recommend expert or extension-office consultation when evidence is insufficient
- Treat discoloration, lesions, rot, or shriveling as possible damage rather than ripeness

## Resume Summary

Developed FieldWise, a Java 21 and Spring AI agricultural advisory platform for Arecanut, Cocoa, and Black Pepper. Integrated Google Gemini multimodal vision and language models with a 54-record CSV knowledge base, crop-filtered RAG retrieval, SHA-256-cached `SimpleVectorStore` persistence, image scanning, structured reporting, and automated JUnit coverage.

## Resume Bullet

Built a Spring Boot agricultural assistant combining Google Gemini multimodal image analysis, RAG over a 54-record CSV knowledge base, disk-cached vector indexing, crop-specific retrieval, image validation, and structured advisory reports for Arecanut, Cocoa, and Black Pepper.
