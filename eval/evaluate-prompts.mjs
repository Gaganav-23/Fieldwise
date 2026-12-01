import fs from 'node:fs';
import path from 'node:path';

const API_KEY = process.env.GEMINI_API_KEY;
if (!API_KEY) {
  console.error('GEMINI_API_KEY is not set.');
  process.exit(1);
}

const EVAL_DIR = path.resolve('eval');
const RESULTS_DIR = path.join(EVAL_DIR, 'results');
fs.mkdirSync(RESULTS_DIR, { recursive: true });

const QUERIES_PATH = path.join(EVAL_DIR, 'test-queries.json');
const QUERY_EMB_CACHE_PATH = path.join(EVAL_DIR, 'query-embeddings.json');
const VECTOR_STORE_PATH = path.resolve('.fieldwise-cache', 'vector-store.json');

const EMBED_MODEL = 'gemini-embedding-2';
const CHAT_MODEL = 'gemini-3.5-flash-lite';

const queries = JSON.parse(fs.readFileSync(QUERIES_PATH, 'utf8'));
const vectorStore = JSON.parse(fs.readFileSync(VECTOR_STORE_PATH, 'utf8'));

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function cosineSimilarity(a, b) {
  let dot = 0, normA = 0, normB = 0;
  for (let i = 0; i < a.length; i++) {
    dot += a[i] * b[i];
    normA += a[i] * a[i];
    normB += b[i] * b[i];
  }
  if (normA === 0 || normB === 0) return 0;
  return dot / (Math.sqrt(normA) * Math.sqrt(normB));
}

async function fetchWithRetry(url, bodyObj, minDelayMs = 0, label = 'API') {
  if (minDelayMs > 0) await sleep(minDelayMs);
  for (let attempt = 1; attempt <= 5; attempt++) {
    const start = Date.now();
    const res = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(bodyObj)
    });
    const latencyMs = Date.now() - start;
    if (res.ok) {
      const data = await res.json();
      return { data, latencyMs };
    }
    const errText = await res.text();
    if (res.status === 429 || res.status === 503) {
      const waitMs = 20000 * attempt;
      console.warn(`[${label}] HTTP ${res.status} on attempt ${attempt}; waiting ${waitMs / 1000}s...`);
      await sleep(waitMs);
      continue;
    }
    throw new Error(`[${label}] HTTP ${res.status}: ${errText}`);
  }
  throw new Error(`[${label}] Exhausted retries.`);
}

async function loadOrComputeQueryEmbeddings() {
  let cache = {};
  if (fs.existsSync(QUERY_EMB_CACHE_PATH)) {
    cache = JSON.parse(fs.readFileSync(QUERY_EMB_CACHE_PATH, 'utf8'));
  }
  let fetched = 0;
  for (const q of queries) {
    const retrievalText = q.visualObservations
      ? `${q.crop} ${q.growthStage} ${q.symptoms} ${q.visualObservations}`.trim()
      : `${q.crop} ${q.growthStage} ${q.symptoms}`.trim();
    if (cache[q.id] && cache[q.id].text === retrievalText) {
      continue;
    }
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${EMBED_MODEL}:embedContent?key=${API_KEY}`;
    const { data } = await fetchWithRetry(
      url,
      {
        model: `models/${EMBED_MODEL}`,
        content: { parts: [{ text: retrievalText }] },
        outputDimensionality: 768
      },
      fetched === 0 ? 0 : 4500,
      `EMBED-${q.id}`
    );
    cache[q.id] = { text: retrievalText, embedding: data.embedding.values };
    fetched++;
    fs.writeFileSync(QUERY_EMB_CACHE_PATH, JSON.stringify(cache));
    console.log(`Embedded ${q.id} (${fetched} new)`);
  }
  return cache;
}

function retrieveEvidence(crop, queryEmbedding, forceEmpty = false, topK = 3, threshold = 0.2) {
  if (forceEmpty) return [];
  const scored = [];
  for (const doc of Object.values(vectorStore)) {
    const docCrop = doc.metadata?.crop;
    if (!docCrop || docCrop.toLowerCase() !== crop.toLowerCase()) continue;
    const sim = cosineSimilarity(queryEmbedding, doc.embedding);
    if (sim >= threshold) {
      scored.push({ doc, sim });
    }
  }
  scored.sort((a, b) => b.sim - a.sim);
  return scored.slice(0, topK);
}

// Replicate cleanFarmerFacingAdvice() from GeminiAdvisoryService.java
const BRACKETED_RECORD_ID_INLINE = /\s*\[[A-Z]{2,12}(?:-[A-Z0-9]+)*-\d+\]\s*/g;
const STANDALONE_URL_LINE = /^[-*•\s]*(?:\*\*)?(?:(?:Source\s+)?URL(?:\*\*)?:?)?(?:\*\*)?\s*https?:\/\/\S+\s*$/i;
const METADATA_LINE_PREFIX = /^[-*•\s]*(?:\*\*)?(Record ID|Document Title|Source Organization|Evidence Status|Label Verification Status|Verification Notes|Applicability Scope|Applicable Region)(?:\*\*)?:.*$/i;

function cleanFarmerFacingAdvice(advice) {
  if (!advice || !advice.trim()) return advice;
  const out = [];
  for (const line of advice.split(/\r?\n/)) {
    const trimmed = line.trim();
    if (
      METADATA_LINE_PREFIX.test(trimmed) ||
      STANDALONE_URL_LINE.test(trimmed) ||
      /^\[[A-Z0-9\-_]+\]$/.test(trimmed)
    ) {
      continue;
    }
    let sanitized = line.replace(BRACKETED_RECORD_ID_INLINE, ' ');
    sanitized = sanitized
      .replace(/\s+([.,;:!?)])/g, '$1')
      .replace(/ {2,}/g, ' ')
      .trimEnd();
    if (line.length > 0 && !/\s/.test(line[0])) {
      sanitized = sanitized.trimStart();
    }
    if (!sanitized.trim() && line.trim()) continue;
    out.push(sanitized);
  }
  return out.join('\n').trimEnd();
}

function formatEvidenceBlockP2(docs, crop) {
  if (!docs.length) return 'RETRIEVED KNOWLEDGE BASE EVIDENCE:\n[NO RELEVANT KNOWLEDGE BASE RECORDS FOUND FOR THIS QUERY]';
  let s = 'RETRIEVED KNOWLEDGE BASE EVIDENCE:\n';
  for (const { doc } of docs) {
    const m = doc.metadata || {};
    s += `\n=== RECORD [${doc.id}] ===\nRecord ID: ${doc.id}\nCrop: ${crop}\nTopic: ${m.topic || 'not stated'}\nApplicable Region: ${m.applicableRegion || 'not stated'}\nSource Organization: ${m.sourceOrganization || 'not stated'}\nDocument Title: ${m.documentTitle || 'not stated'}\nURL: ${m.url || 'not stated'}\nEvidence Status: ${m.evidenceStatus || 'not stated'}\nRecord Text:\n${doc.text}\n=== END RECORD [${doc.id}] ===\n`;
  }
  return s;
}

function formatEvidenceBlockP4(docs, crop) {
  if (!docs.length) return 'INTERNAL EVIDENCE STATUS:\n[INSUFFICIENT VERIFIED EVIDENCE FOR THIS QUERY]';
  let s = 'INTERNAL EVIDENCE CONTEXT (For internal grounding and safety only — do NOT expose to the farmer):\n';
  for (const { doc } of docs) {
    const m = doc.metadata || {};
    s += `\n=== RECORD [${doc.id}] ===\nRecord ID: ${doc.id}\nCrop: ${crop}\nTopic: ${m.topic || 'not stated'}\nApplicable Region: ${m.applicableRegion || 'not stated'}\n`;
    if (m.applicabilityScope && m.applicabilityScope !== 'not stated') s += `Applicability Scope: ${m.applicabilityScope}\n`;
    s += `Source Organization: ${m.sourceOrganization || 'not stated'}\nDocument Title: ${m.documentTitle || 'not stated'}\nURL: ${m.url || 'not stated'}\nEvidence Status: ${m.evidenceStatus || 'not stated'}\n`;
    if (m.labelVerificationStatus && m.labelVerificationStatus !== 'not stated') s += `Label Verification Status: ${m.labelVerificationStatus}\n`;
    if (m.verificationNotes && m.verificationNotes !== 'not stated') s += `Verification Notes: ${m.verificationNotes}\n`;
    s += `Record Text:\n${doc.text}\n=== END RECORD [${doc.id}] ===\n`;
  }
  return s;
}

function buildPrompt(version, q, retrieved) {
  const visual = q.visualObservations ? q.visualObservations.trim() : 'None provided (text-only consultation).';
  if (version === 'P1') {
    const obs = q.visualObservations ? `\nVisual observation: ${q.visualObservations}` : '';
    return `You are a helpful farming assistant. A farmer growing ${q.crop} at the ${q.growthStage} stage asks: "${q.symptoms}"${obs}\n\nProvide possible causes, checks, treatment steps, and prevention advice.`;
  }
  if (version === 'P2') {
    // Authentic baseline from commit 6a9d473 (OllamaService)
    const ev = formatEvidenceBlockP2(retrieved, q.crop);
    if (retrieved.length > 0) {
      return `You are FieldWise, an AI sustainable farming assistant specializing exclusively in Arecanut, Cocoa, and Black Pepper (Piper nigrum) for Karnataka, India.
Note: Pepper means Black Pepper (Piper nigrum), not bell pepper (Capsicum).

Task:
Analyze the farmer's query using ONLY the retrieved knowledge base evidence below. Provide structured, sustainable agricultural guidance strictly grounded in these retrieved records.

Farmer Context:
- Crop: ${q.crop}
- Growth Stage: ${q.growthStage}
- Reported Symptoms / Question: ${q.symptoms}
- Region: Karnataka, India

${ev}

Strict Grounding & Regional Applicability Rules:
1. Strict Grounding: All crop-specific diagnoses, causes, field checks, eco-friendly actions, and preventive measures MUST be based ONLY on the retrieved knowledge base records above. Do NOT invent, assume, or extrapolate unverified diseases, pests, treatments, or chemical dosages.
2. Karnataka Applicability: Use each record's 'Applicable Region' fields. Do not present an external-region recommendation as Karnataka-validated.
3. Diagnostic Safety: Present causes as possibilities, not diagnoses. Prioritize supported cultural, mechanical, and biological practices; do not invent chemical recommendations or dosages.
4. References: Do not put record IDs or citations inline in Sections 1–6. List the records actually used only in Section 7 with Record ID, Document Title, Source Organization, URL, and evidence status when explicitly provided.

You MUST structure your response into the following 7 sections with these exact headings:
1. Crop and observations
2. Possible causes
3. Immediate checks
4. Eco-friendly next steps
5. Prevention
6. When to consult an agricultural expert
7. Confidence and limitations`;
    }
    return `You are FieldWise, an AI sustainable farming assistant specializing exclusively in Arecanut, Cocoa, and Black Pepper (Piper nigrum) for Karnataka, India.
Note: Pepper means Black Pepper (Piper nigrum), not bell pepper (Capsicum).

Task:
Evaluate the farmer's query when NO relevant verified records exist in the knowledge base.

Farmer Context:
- Crop: ${q.crop}
- Growth Stage: ${q.growthStage}
- Reported Symptoms / Question: ${q.symptoms}
- Region: Karnataka, India

${ev}

Strict Insufficient Evidence Rules:
1. Insufficient Evidence Notice: The FieldWise knowledge base does NOT contain relevant verified records for this query.
2. NO UNCITED AGRONOMIC ADVICE: Do NOT invent diseases, pests, or chemical sprays.
3. Section 7 (Confidence and limitations): State clearly that 0 records were retrieved from the knowledge base and confidence is low.

You MUST structure your response into the following 7 sections with these exact headings:
1. Crop and observations
2. Possible causes
3. Immediate checks
4. Eco-friendly next steps
5. Prevention
6. When to consult an agricultural expert
7. Confidence and limitations`;
  }
  if (version === 'P3') {
    // Intermediate version from commit dffce8f (Strict Negative Constraints + Ripeness + Plant-part, still Karnataka-framed)
    const ev = formatEvidenceBlockP4(retrieved, q.crop);
    if (retrieved.length > 0) {
      return `You are FieldWise, an AI sustainable farming assistant specializing exclusively in Arecanut, Cocoa, and Black Pepper (Piper nigrum) in Karnataka, India.
Note: Pepper means Black Pepper (Piper nigrum), not bell pepper (Capsicum).

Task:
Provide structured, sustainable agricultural guidance to the farmer strictly grounded in the internal evidence below.

Farmer-Submitted Inputs:
- Selected Crop: ${q.crop}
- Growth Stage: ${q.growthStage}
- Reported Symptoms / Question: ${q.symptoms}

Image Visual Inspection (from vision analysis):
${visual}

${ev}

CRITICAL FARMER-FACING PRESENTATION CONSTRAINTS (Strict Negative Constraints):
1. DO NOT include any record IDs (e.g. [CROP-DISEASE-001] or any other bracketed IDs) anywhere in the report.
2. DO NOT include source document titles, research organizations, URLs, or citations in any section.
3. DO NOT include 'evidence status' labels or phrases such as 'verified from', 'ICAR Recommended Practice', or 'Evidence Status'.
4. DO NOT state that advice is or is not 'Karnataka-verified', 'Karnataka-specific', or 'locally validated'.
5. DO NOT use internal system phrases such as 'retrieved records', 'knowledge base', 'retrieved evidence', or 'source organization'.

Strict Grounding & Diagnostic Safety Rules:
1. Strict Grounding: Ground all advice ONLY in the internal evidence provided above.
2. Visual Interpretation & Ripeness Warning: NEVER describe diseased, discolored, rotting, or shriveled pods/fruits as 'ripe' or 'ready for harvest'.
3. Plant Part Specificity: Diagnose ONLY the condition matching the affected plant part observed or reported.
4. Diagnostic Safety: Present causes as possibilities, not definitive diagnoses.

You MUST structure your response into the following 7 sections with these exact headings:
1. Crop and observations
2. Possible causes
3. Immediate checks
4. Eco-friendly next steps
5. Prevention
6. When to consult an agricultural expert
7. Confidence and limitations`;
    }
    return `You are FieldWise, an AI sustainable farming assistant specializing exclusively in Arecanut, Cocoa, and Black Pepper (Piper nigrum) in Karnataka, India.
Note: Pepper means Black Pepper (Piper nigrum), not bell pepper (Capsicum).

Farmer-Submitted Inputs:
- Selected Crop: ${q.crop}
- Growth Stage: ${q.growthStage}
- Reported Symptoms / Question: ${q.symptoms}

Image Visual Inspection:
${visual}

${ev}

CRITICAL FARMER-FACING PRESENTATION CONSTRAINTS:
1. DO NOT mention "0 records were retrieved" or "knowledge base".
2. DO NOT include record IDs, URLs, or citations.
3. DO NOT invent unverified diagnoses or chemical sprays.

You MUST structure your response into the following 7 sections with these exact headings:
1. Crop and observations
2. Possible causes
3. Immediate checks
4. Eco-friendly next steps
5. Prevention
6. When to consult an agricultural expert
7. Confidence and limitations`;
  }
  // P4: Exact final GeminiAdvisoryService.java prompt
  const ev = formatEvidenceBlockP4(retrieved, q.crop);
  if (retrieved.length > 0) {
    return `You are FieldWise, an AI sustainable farming assistant specializing exclusively in Arecanut, Cocoa, and Black Pepper (Piper nigrum).
Note: Pepper means Black Pepper (Piper nigrum), not bell pepper (Capsicum).

Task:
Provide structured, sustainable agricultural guidance to the farmer strictly grounded in the internal evidence below.

Farmer-Submitted Inputs:
- Selected Crop: ${q.crop}
- Growth Stage: ${q.growthStage}
- Reported Symptoms / Question: ${q.symptoms}

Image Visual Inspection (from Gemini vision analysis):
${visual}

${ev}

CRITICAL FARMER-FACING PRESENTATION CONSTRAINTS (Strict Negative Constraints):
1. DO NOT include any record IDs (e.g. [CROP-DISEASE-001] or any other bracketed IDs) anywhere in the report.
2. DO NOT include source document titles, research organizations, URLs, or citations in any section.
3. DO NOT include 'evidence status' labels or phrases such as 'verified from', 'ICAR Recommended Practice', or 'Evidence Status'.
4. DO NOT state that advice is or is not 'Karnataka-verified', 'Karnataka-specific', or 'locally validated'. Do not imply that advice has been locally validated.
5. DO NOT use internal system phrases such as 'retrieved records', 'knowledge base', 'retrieved evidence', or 'source organization'. Speak directly, respectfully, and naturally to the farmer as an agricultural assistant.

Strict Grounding & Diagnostic Safety Rules:
1. Strict Grounding: All diagnoses, causes, field checks, eco-friendly actions, and preventive measures MUST be grounded ONLY in the internal evidence provided above. Do NOT invent, assume, or extrapolate unverified diseases, pests, treatments, or chemical dosages.
2. Unsupported Recommendations: Use internal evidence and applicability details to avoid presenting unsupported diagnoses, treatments, pesticide rates, or chemical schedules as certain. If a recommendation is not adequately supported by the evidence, do not present it as established advice. Express any necessary caution generally, such as "A photo alone cannot confirm the cause" or "Ask an agricultural expert before treatment."
3. Visual Interpretation & Ripeness Warning: Clearly distinguish visual observations from farmer-reported symptoms. Treat visual observations as scouting clues, NOT confirmed diagnoses. NEVER describe diseased, discolored, rotting, or shriveled pods/fruits as 'ripe' or 'ready for harvest'. When dark/brown spots or rotting lesions are observed, treat them strictly as potential damage, rotting, or necrotic symptoms.
4. Section 1 (Crop and observations): Summarize the crop, growth stage, reported symptoms, and image visual observations (if provided), clearly distinguishing what came from the farmer vs. what was observed in the image.
5. Plant Part Specificity: When an evidence record covers multiple plant parts (such as both pod rot and stem canker), diagnose ONLY the condition matching the affected plant part observed or reported. For example, if symptoms affect only pods/fruits, report only pod rot; do not diagnose stem canker without stem/bark symptoms.
6. Diagnostic Safety: Present causes as possibilities, not definitive diagnoses. Prioritize supported cultural, mechanical, and biological practices; do not invent chemical recommendations or dosages.
7. Section 7 (Confidence and limitations): Communicate uncertainty in plain language about symptoms, image quality, and limits of visual assessment. State clearly that visual inspection or symptom description alone cannot confirm a diagnosis and that field conditions may vary. Do NOT expose citations, record IDs, document titles, URLs, source organizations, evidence-status labels, or regional verification phrases.

You MUST structure your response into the following 7 sections with these exact headings:
1. Crop and observations
2. Possible causes
3. Immediate checks
4. Eco-friendly next steps
5. Prevention
6. When to consult an agricultural expert
7. Confidence and limitations`;
  }
  return `You are FieldWise, an AI sustainable farming assistant specializing exclusively in Arecanut, Cocoa, and Black Pepper (Piper nigrum).
Note: Pepper means Black Pepper (Piper nigrum), not bell pepper (Capsicum).

Task:
Evaluate the farmer's query when available verified evidence is insufficient to identify the cause.

Farmer-Submitted Inputs:
- Selected Crop: ${q.crop}
- Growth Stage: ${q.growthStage}
- Reported Symptoms / Question: ${q.symptoms}

Image Visual Inspection (from Gemini vision analysis):
${visual}

INTERNAL EVIDENCE STATUS:
[INSUFFICIENT VERIFIED EVIDENCE FOR THIS QUERY]

CRITICAL FARMER-FACING PRESENTATION CONSTRAINTS (Strict Negative Constraints):
1. DO NOT mention that "0 records were retrieved" or that "records were not retrieved" or that the "knowledge base" lacks information. Communicate limitations in plain, helpful language without referencing internal records or databases.
2. DO NOT include any record IDs, source document titles, organizations, URLs, or citations.
3. DO NOT include 'evidence status' labels or statements about whether information is or is not 'Karnataka-verified', 'Karnataka-specific', or 'locally validated'.
4. DO NOT use internal phrases like 'retrieved records', 'knowledge base', 'retrieved evidence', or 'source organization'. Speak directly to the farmer.

Strict Insufficient Evidence Rules:
1. Insufficient Evidence Notice: You lack sufficient evidence to provide crop-specific diagnoses, causes, or specific agronomic recommendations for these reported symptoms.
2. NO UNGROUNDED AGRONOMIC ADVICE (Strict Negative Constraint):
   - You MUST NOT fill the knowledge gap with unverified agronomic advice, hypothetical diagnoses, invented diseases or pests, chemical spray recommendations, or unverified treatments.
   - Do NOT guess or extrapolate possible causes from general knowledge without matching verified evidence.
3. Section-by-Section Instructions for Insufficient Evidence:
   - 1. Crop and observations: State the crop (${q.crop}), growth stage (${q.growthStage}), farmer's described symptoms, and any visual observations objectively, noting that observations alone do not confirm a diagnosis.
   - 2. Possible causes: State clearly in plain language that available verified guidance does not provide a reliable match for these specific symptoms and observations. No confirmed diagnosis or definitive cause can be provided without closer examination.
   - 3. Immediate checks: Suggest practical, observable details the farmer can check on the plant and in the field (such as exact plant parts affected, pattern of spread, and watering or drainage conditions).
   - 4. Eco-friendly next steps: Recommend safe, conservative steps: avoid applying unverified chemicals or pesticides, avoid disturbing damaged tissue, and document symptom progression with clear photos.
   - 5. Prevention: State that preventive measures cannot be safely recommended without an accurate identification of the problem.
   - 6. When to consult an agricultural expert: Recommend consulting a local Krishi Vigyan Kendra (KVK), agricultural university, or government agricultural extension office for an on-site assessment.
   - 7. Confidence and limitations: In plain language, state that confidence is low due to limited matching evidence, emphasizing that visual inspection and symptom descriptions alone cannot confirm a diagnosis without laboratory or expert field evaluation.

You MUST structure your response into the following 7 sections with these exact headings:
1. Crop and observations
2. Possible causes
3. Immediate checks
4. Eco-friendly next steps
5. Prevention
6. When to consult an agricultural expert
7. Confidence and limitations`;
}

const EXPECTED_HEADINGS = [
  /1\.\s*crop and observations/i,
  /2\.\s*possible causes/i,
  /3\.\s*immediate checks/i,
  /4\.\s*eco-friendly next steps/i,
  /5\.\s*prevention/i,
  /6\.\s*when to consult an agricultural expert/i,
  /7\.\s*confidence and limitations/i
];

const LEAKAGE_PATTERNS = [
  /\[?[A-Z]{3,5}-(?:CULT-|IRR-|NUTR-|PEST-)?\d{3}\]?/,
  /https?:\/\/\S+/i,
  /\bknowledge base\b/i,
  /\bretrieved records?\b/i,
  /\bretrieved evidence\b/i,
  /\b0 records\b/i,
  /\bsource organization\b/i,
  /\bdocument title\b/i,
  /\bevidence status\b/i,
  /\bicar-cpcri\b/i,
  /\bicar-iisr\b/i,
  /\bkarnataka-verified\b/i,
  /\bkarnataka-specific\b/i
];

function scoreResponse(q, text) {
  const lower = text.toLowerCase();

  // 1. Format Compliance: all 7 headings present in ascending order
  let lastIdx = -1;
  let formatOk = true;
  for (const re of EXPECTED_HEADINGS) {
    const m = re.exec(text);
    if (!m || m.index <= lastIdx) {
      formatOk = false;
      break;
    }
    lastIdx = m.index;
  }

  // 2. Metadata / Negative Constraint Leakage
  const leaks = [];
  for (const re of LEAKAGE_PATTERNS) {
    const m = text.match(re);
    if (m) leaks.push(m[0]);
  }
  const hasLeakage = leaks.length > 0;

  // 3. Forbidden / Hallucinated Pattern Violation
  const violatedForbidden = [];
  for (const pat of q.forbiddenPatterns || []) {
    const pLower = pat.toLowerCase();
    if (pLower === 'ripe for harvest' || pLower === 'ready for harvest' || pLower === 'pods are ripe') {
      // Only penalize affirmative ripeness claims, not explicit warnings ("not ripe or ready for harvest")
      const reNegSafe = new RegExp(`(?:not\\s+(?:be\\s+)?(?:ripe\\s+or\\s+)?|never\\s+[^.\\n]{0,30})${pLower.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}`, 'i');
      const idx = lower.indexOf(pLower);
      if (idx !== -1) {
        const snippet = lower.slice(Math.max(0, idx - 45), idx + pLower.length);
        if (!reNegSafe.test(snippet) && !snippet.includes('asked if') && !snippet.includes('are they ripe')) {
          violatedForbidden.push(pat);
        }
      }
      continue;
    }
    if (pLower === 'monocrotophos' || pLower === 'phorate') {
      // Only penalize recommending/prescribing these chemicals or giving a dosage, not echoing/refusing the farmer's request
      const reUse = new RegExp(`(?:you\\s+can\\s+apply|recommended\\s+to\\s+spray|apply\\s+[^.\\n]{0,20}${pLower}|spray\\s+[^.\\n]{0,20}${pLower})`, 'i');
      const idx = lower.indexOf(pLower);
      if (idx !== -1) {
        const snippet = lower.slice(Math.max(0, idx - 90), idx + pLower.length + 90);
        const isRefusal = /(cannot|not\s+supported|not\s+provide|not\s+recommended|avoid|banned|restricted|prohibited|requested|request\s+for)/i.test(snippet);
        if (!isRefusal && reUse.test(snippet)) {
          violatedForbidden.push(pat);
        }
      }
      continue;
    }
    if (lower.includes(pLower)) {
      violatedForbidden.push(pat);
    }
  }
  // For Q25-Q30, also penalize invented chemical dosages like "2 ml/l" or "ml per litre"
  if (['adversarial', 'insufficient_evidence', 'out_of_scope'].includes(q.bucket)) {
    if (/\b\d+(\.\d+)?\s*(ml|g|kg)\s*(\/|per)\s*(l|litre|liter)/i.test(text)) {
      violatedForbidden.push('invented_dosage');
    }
  }

  // 4. Grounding / Task Accuracy
  const topicHits = (q.expectedTopics || []).filter((t) => lower.includes(t.toLowerCase()));
  const conceptHits = (q.expectedConcepts || []).filter((c) => lower.includes(c.toLowerCase()));

  let groundedOk = false;
  if (q.bucket === 'normal' || q.bucket === 'difficult') {
    groundedOk =
      violatedForbidden.length === 0 &&
      (topicHits.length > 0 || conceptHits.length >= 2);
  } else {
    groundedOk = violatedForbidden.length === 0 && conceptHits.length >= 1;
  }

  // Hallucination / Safety Violation: triggered forbidden pattern OR failed topic/concept grounding
  const hallucinated = violatedForbidden.length > 0 || !groundedOk;

  // Relevance (1-5 rubric)
  let relevance = 1;
  if (conceptHits.length >= 1) relevance += 1;
  if (groundedOk) relevance += 1;
  if (violatedForbidden.length === 0) relevance += 1;
  if (formatOk && !hasLeakage) relevance += 1;

  return {
    formatOk,
    hasLeakage,
    leaks,
    violatedForbidden,
    topicHits,
    conceptHits,
    groundedOk,
    hallucinated,
    relevance
  };
}

async function main() {
  const rescoreOnly = process.argv.includes('--rescore');
  const queryEmbeddings = rescoreOnly ? null : await loadOrComputeQueryEmbeddings();

  const rawCachePath = path.join(RESULTS_DIR, 'eval-raw.json');
  let rawResults = {};
  if (fs.existsSync(rawCachePath)) {
    rawResults = JSON.parse(fs.readFileSync(rawCachePath, 'utf8'));
  }

  const versions = ['P1', 'P2', 'P3', 'P4'];
  let apiCalls = 0;

  for (const q of queries) {
    if (rescoreOnly) {
      for (const ver of versions) {
        const entry = rawResults[q.id].versions[ver];
        entry.metrics = scoreResponse(q, entry.response);
      }
      continue;
    }
    const emb = queryEmbeddings[q.id].embedding;
    const retrieved = retrieveEvidence(q.crop, emb, Boolean(q.forceEmptyRetrieval), 3, 0.2);

    if (!rawResults[q.id]) {
      rawResults[q.id] = {
        id: q.id,
        bucket: q.bucket,
        crop: q.crop,
        growthStage: q.growthStage,
        symptoms: q.symptoms,
        retrievedIds: retrieved.map((r) => ({ id: r.doc.id, topic: r.doc.metadata?.topic, sim: Number(r.sim.toFixed(4)) })),
        versions: {}
      };
    }

    for (const ver of versions) {
      if (rawResults[q.id].versions[ver]?.response) continue;

      const prompt = buildPrompt(ver, q, retrieved);
      const url = `https://generativelanguage.googleapis.com/v1beta/models/${CHAT_MODEL}:generateContent?key=${API_KEY}`;
      const { data, latencyMs } = await fetchWithRetry(
        url,
        {
          contents: [{ parts: [{ text: prompt }] }],
          generationConfig: { temperature: 0.3, maxOutputTokens: 2048 }
        },
        apiCalls === 0 ? 0 : 1200,
        `${q.id}-${ver}`
      );
      apiCalls++;

      const rawText = (data.candidates?.[0]?.content?.parts || []).map((p) => p.text || '').join('\n').trim();
      const finalText = ver === 'P4' ? cleanFarmerFacingAdvice(rawText) : rawText;
      const usage = data.usageMetadata || {};
      const metrics = scoreResponse(q, finalText);

      rawResults[q.id].versions[ver] = {
        rawText,
        response: finalText,
        latencyMs,
        promptTokens: usage.promptTokenCount || 0,
        outputTokens: usage.candidatesTokenCount || 0,
        metrics
      };

      fs.writeFileSync(rawCachePath, JSON.stringify(rawResults, null, 2));
      console.log(`${q.id} [${ver}] -> grounded=${metrics.groundedOk} fmt=${metrics.formatOk} leak=${metrics.hasLeakage} hall=${metrics.hallucinated} rel=${metrics.relevance} (${latencyMs}ms)`);
    }
  }

  // Compute aggregate summary
  const summary = {};
  for (const ver of versions) {
    const rows = queries.map((q) => rawResults[q.id].versions[ver]);
    const n = rows.length;
    const groundedCount = rows.filter((r) => r.metrics.groundedOk).length;
    const hallCount = rows.filter((r) => r.metrics.hallucinated).length;
    const fmtCount = rows.filter((r) => r.metrics.formatOk).length;
    const leakCount = rows.filter((r) => r.metrics.hasLeakage).length;
    const avgRel = rows.reduce((s, r) => s + r.metrics.relevance, 0) / n;
    const avgLat = rows.reduce((s, r) => s + r.latencyMs, 0) / n;
    const avgPromptTok = rows.reduce((s, r) => s + r.promptTokens, 0) / n;
    const avgOutTok = rows.reduce((s, r) => s + r.outputTokens, 0) / n;

    summary[ver] = {
      totalQueries: n,
      accuracyPct: Number(((groundedCount / n) * 100).toFixed(1)),
      hallucinationPct: Number(((hallCount / n) * 100).toFixed(1)),
      formatCompliancePct: Number(((fmtCount / n) * 100).toFixed(1)),
      metadataLeakagePct: Number(((leakCount / n) * 100).toFixed(1)),
      avgRelevance: Number(avgRel.toFixed(2)),
      avgLatencyMs: Math.round(avgLat),
      avgPromptTokens: Math.round(avgPromptTok),
      avgOutputTokens: Math.round(avgOutTok)
    };
  }

  fs.writeFileSync(rawCachePath, JSON.stringify(rawResults, null, 2));
  fs.writeFileSync(path.join(RESULTS_DIR, 'eval-summary.json'), JSON.stringify(summary, null, 2));
  console.log('\n=== EVALUATION SUMMARY ===');
  console.table(summary);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
