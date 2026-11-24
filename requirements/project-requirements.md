# FieldWise Project Requirements

## Functional requirements

- Support only Arecanut, Cocoa, and Black Pepper, for farmers in Karnataka.
- Ask for the Karnataka district or local growing conditions when they affect advice.
- Track source provenance separately from Karnataka applicability. Do not treat a source organization's location as proof that its information is either applicable or inapplicable to Karnataka.
- Distinguish Karnataka-supported guidance, regional guidance requiring local validation, and unverified claims at the knowledge-record level. Do not present regional or unverified recommendations as Karnataka-validated advice.
- Tailor advice to district and farm conditions only when those details are provided or supported by retrieved evidence; ask a focused follow-up when missing information materially affects a recommendation.
- Prioritize scanner images captured in Karnataka; do not treat external-region images as proof of local model performance.
- Accept crop, growth stage, symptoms, and an optional image; optionally collect district/taluk, soil or soil-test details, recent farmer-observed weather, and irrigation/drainage conditions.
- Treat farmer-reported soil and weather details as observations, not laboratory measurements or live forecast data; do not imply that FieldWise fetches live weather.
- Use Ollama for local text and image analysis.
- Use RAG for crop-grounded responses.
- Reject unsupported crops clearly.
- Ask follow-up questions when information is missing.
- Return structured, sustainable farming guidance.
- Mark conclusions as uncertain when evidence is insufficient.
- Direct users to an agricultural expert when symptoms are severe or unresolved.

## Text response format

1. Crop and observations
2. Possible causes
3. Immediate checks
4. Eco-friendly next steps
5. Prevention
6. When to consult an agricultural expert
7. Confidence and limitations
