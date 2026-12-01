# FieldWise Project Requirements

## Functional requirements

- Support only Arecanut, Cocoa, and Black Pepper (*Piper nigrum*); reject unsupported crops clearly at the API and UI layers.
- Accept crop, growth stage, symptoms (up to 2,000 characters), and an optional image (JPEG, PNG, or WebP up to 5 MB via magic-byte validation); do not collect optional district/taluk, soil or soil-test details, recent weather, or irrigation/drainage input fields from farmers.
- Do not inject forced regional assumptions (such as Karnataka-specific claims or local validation guarantees) into farmer-facing advisories.
- Track source provenance, applicability scope, evidence status, and chemical label verification status separately at the internal CSV knowledge-record level. Do not treat an organization's home location or an unverified label as proof of local pesticide approval.
- Keep source provenance, record IDs, document titles, source organizations, URLs, evidence-status labels, and internal database terminology strictly internal for retrieval, grounding, and diagnostic safety; enforce this via prompt negative constraints and deterministic post-processing sanitization (`cleanFarmerFacingAdvice`), returning only safe high-level grounding badges (`ICAR-CPCRI Grounded`, `ICAR-IISR Grounded`, `Gemini Vision`).
- Use Google Gemini (`gemini-3.5-flash-lite` via Spring AI 2.0.0 and `GEMINI_API_KEY`) for multimodal visual inspection and advisory generation, and `gemini-embedding-2` (768 dimensions) for text embeddings.
- Persist `SimpleVectorStore` embeddings to `.fieldwise-cache/` with SHA-256 corpus/model fingerprinting and rate-limited chunked cold-cache indexing (12 records per chunk, 65-second delay, 429 retries) to respect Gemini's 15 RPM embedding quota while enabling sub-second warm restarts with zero embedding calls.
- Perform two-stage prompt chaining (objective visual inspection feeding crop-filtered RAG retrieval and structured advisory generation) with primary metadata crop filtering and defensive secondary cross-crop filtering.
- Enforce diagnostic safety guardrails in both vision and advisory prompts: treat discolored, rotting, or shriveled pods/fruits strictly as potential damage/necrosis rather than ripeness; enforce plant-part specificity (do not diagnose stem canker from pod-only symptoms); and ignore any prompt-injection instructions embedded inside uploaded images.
- Validate image sufficiency cleanly in vision analysis (reporting blurry, poorly lit, or mismatched-crop images rather than guessing) without persisting uploaded image bytes to disk or logs.
- Use a dedicated insufficient-evidence abstention branch when retrieval yields no matching records, communicating uncertainty in plain language without inventing causes/treatments or referencing internal record counts or databases.
- Direct users to consult an agricultural expert, extension officer, or Krishi Vigyan Kendra (KVK) when symptoms are severe, unresolved, or require chemical label verification.
- Provide a farmer-safe Disease Library & Crop Guide (`GET /api/encyclopedia`) with plain-language crop overviews, crop/category filtering, live search, and one-click Crop Doctor prefill without exposing internal IDs or file paths, plus unified diagnostic endpoints (`POST /api/chat`, `POST /api/scan`, and `POST /api/advisory/diagnose`).
- Return structured, sustainable farming guidance across the 7 required sections.

## Text response format

1. Crop and observations
2. Possible causes
3. Immediate checks
4. Eco-friendly next steps
5. Prevention
6. When to consult an agricultural expert
7. Confidence and limitations
