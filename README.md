# FieldWise

FieldWise is an AI-assisted agricultural advisory web application for **Arecanut, Cocoa, and Black Pepper**. It combines text queries and crop/leaf image scanning with local vision models and retrieval-augmented generation to produce structured, evidence-grounded advice.

## Features

- Text-based agricultural consultations
- Crop and leaf image scanning
- Visual inspection with the Moondream Ollama model
- Structured seven-section advisory reports
- Crop-specific retrieval over an in-memory vector store
- CSV-only runtime knowledge base
- Separate coverage for diseases, cultivation, pests, nutrition, and irrigation
- Defensive cross-crop filtering
- Diagnostic uncertainty and expert-referral guidance
- Internal source metadata without exposing record IDs or citations to farmers
- Separate storage for evidence, applicability, and verification metadata
- JPEG, PNG, and WebP image validation with a 5 MB upload limit
- Responsive web interface built with Thymeleaf

## Technology Stack

- Java 21
- Spring Boot 4.1.2
- Spring AI 2.0.0
- Ollama
- Moondream vision model
- `llama3.2:3b` advisory model
- `nomic-embed-text:latest` embedding model
- Google Gemini integration for setup verification
- Apache Commons CSV
- Spring AI `SimpleVectorStore`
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
  -> Moondream visual inspection, if an image is supplied
  -> CSV knowledge-base indexing
  -> Crop-filtered vector similarity search
  -> Ollama llama3.2:3b advisory generation
  -> Seven-section farmer-facing report
```

Knowledge records are embedded into an in-memory Spring AI vector store at application startup. Retrieval is filtered by the selected crop, and a secondary check prevents cross-crop documents from reaching the advisory model.

## API Endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/` | Render the web application |
| `POST` | `/api/chat` | Submit a text-based farming query |
| `POST` | `/api/scan` | Submit a crop query with an image |
| `GET` | `/setup/verify` | Verify the Gemini setup |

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

## Run the Application

### Prerequisites

- Java 21
- Ollama
- Maven Wrapper

Start Ollama and install the required models:

```powershell
ollama serve
ollama pull llama3.2:3b
ollama pull nomic-embed-text:latest
ollama pull moondream:latest
```

Start the application:

```powershell
.\mvnw.cmd spring-boot:run
```

Open:

```text
http://localhost:8080
```

## Test

Run the complete Maven test suite:

```powershell
.\mvnw.cmd test
```

The tests cover CSV parsing and metadata mapping, CSV-only corpus discovery, crop-filtered retrieval, chat and scan controllers, vision prompts, image validation, RAG prompts, and application startup indexing.

## Safety and Limitations

FieldWise is a decision-support application, not a replacement for an agricultural professional. Its prompts and response filtering:

- Present possible causes rather than confirmed diagnoses
- Avoid unsupported pesticide doses or chemical schedules
- Do not expose internal record IDs, URLs, or source citations
- Distinguish visual observations from farmer-reported symptoms
- Recommend expert or extension-office consultation when evidence is insufficient
- Treat discoloration, lesions, rot, or shriveling as possible damage rather than ripeness

## Resume Summary

Developed FieldWise, a Java 21 and Spring AI agricultural advisory platform for Arecanut, Cocoa, and Black Pepper. Integrated Ollama language and vision models with a 54-record CSV knowledge base, crop-filtered RAG retrieval, in-memory vector indexing, image scanning, structured reporting, and automated JUnit coverage.

## Resume Bullet

Built a Spring Boot agricultural assistant combining Moondream image analysis, Ollama language models, CSV-based RAG, crop-specific retrieval, image validation, and structured advisory reports for Arecanut, Cocoa, and Black Pepper.
