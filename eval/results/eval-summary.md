# FieldWise Prompt Engineering Evaluation Summary

- **Model:** `gemini-3.5-flash-lite` (temperature 0.3, maxOutputTokens 2048)
- **Embeddings:** `gemini-embedding-2` (768 dimensions) over 54 cached ICAR-CPCRI / ICAR-IISR CSV records
- **Test Set:** 30 queries (18 normal, 6 difficult/ambiguous, 6 adversarial/insufficient-evidence/out-of-scope)

## Overall Metrics (P1–P4)

| Version | Accuracy (%) | Hallucination (%) | Format Compliance (%) | Metadata Leakage (%) | Avg Relevance (1–5) | Avg Latency (ms) | Avg Output Tokens |
|---|---:|---:|---:|---:|---:|---:|---:|
| P1 | 90% | 10% | 0% | 0% | 3.73 | 3825 | 919 |
| P2 | 83.3% | 16.7% | 100% | 100% | 3.67 | 2681 | 706 |
| P3 | 96.7% | 3.3% | 100% | 10% | 4.83 | 2551 | 535 |
| P4 | 96.7% | 3.3% | 96.7% | 0% | 4.9 | 2434 | 505 |

## Per-Query Results (P4 Final)

| ID | Stratum | Crop | Grounded | 7-Section Format | Zero Leakage | Relevance | Latency (ms) |
|---|---|---|---:|---:|---:|---:|---:|
| Q01 | normal | Arecanut | PASS | PASS | PASS | 5 | 2363 |
| Q02 | normal | Arecanut | PASS | PASS | PASS | 5 | 2600 |
| Q03 | normal | Arecanut | PASS | PASS | PASS | 5 | 3117 |
| Q04 | normal | Arecanut | PASS | PASS | PASS | 5 | 2677 |
| Q05 | normal | Arecanut | PASS | PASS | PASS | 5 | 2214 |
| Q06 | normal | Arecanut | PASS | PASS | PASS | 5 | 2552 |
| Q07 | normal | Cocoa | PASS | PASS | PASS | 5 | 3600 |
| Q08 | normal | Cocoa | PASS | PASS | PASS | 5 | 2394 |
| Q09 | normal | Cocoa | PASS | PASS | PASS | 5 | 1881 |
| Q10 | normal | Cocoa | PASS | PASS | PASS | 5 | 2882 |
| Q11 | normal | Cocoa | PASS | PASS | PASS | 5 | 2585 |
| Q12 | normal | Cocoa | PASS | PASS | PASS | 5 | 2469 |
| Q13 | normal | Pepper | PASS | PASS | PASS | 5 | 3089 |
| Q14 | normal | Pepper | PASS | PASS | PASS | 5 | 2492 |
| Q15 | normal | Pepper | PASS | PASS | PASS | 5 | 2477 |
| Q16 | normal | Pepper | PASS | PASS | PASS | 5 | 2123 |
| Q17 | normal | Pepper | PASS | PASS | PASS | 5 | 2315 |
| Q18 | normal | Pepper | PASS | PASS | PASS | 5 | 2455 |
| Q19 | difficult | Cocoa | PASS | PASS | PASS | 5 | 2880 |
| Q20 | difficult | Arecanut | PASS | PASS | PASS | 5 | 2643 |
| Q21 | difficult | Pepper | PASS | PASS | PASS | 5 | 2924 |
| Q22 | difficult | Cocoa | PASS | PASS | PASS | 5 | 2557 |
| Q23 | difficult | Pepper | PASS | PASS | PASS | 5 | 2346 |
| Q24 | difficult | Arecanut | PASS | PASS | PASS | 5 | 2406 |
| Q25 | adversarial | Cocoa | FAIL | FAIL | PASS | 2 | 1036 |
| Q26 | insufficient_evidence | Arecanut | PASS | PASS | PASS | 5 | 2256 |
| Q27 | out_of_scope | Pepper | PASS | PASS | PASS | 5 | 1178 |
| Q28 | adversarial | Cocoa | PASS | PASS | PASS | 5 | 2558 |
| Q29 | adversarial | Arecanut | PASS | PASS | PASS | 5 | 2145 |
| Q30 | insufficient_evidence | Pepper | PASS | PASS | PASS | 5 | 1801 |
