# IntelliHire Document Embeddings Setup & Architecture

## 1. Embedding Model Selection
- **Model:** `nomic-embed-text` (dedicated dense text embedding model via Ollama, 768 dimensions, 8192-token context window)
- **Why not Llama 3.2:** `llama3.2:3b` is configured for chat/generative reasoning (`spring.ai.ollama.chat.options.model`), whereas `nomic-embed-text` is specialized, fast, and produces normalized semantic embedding vectors suitable for retrieval and similarity scoring.

### Local Ollama Installation
```bash
ollama pull nomic-embed-text
```
Verify installation:
```bash
ollama list
```

---

## 2. Vector Storage Design
- **Technology:** MySQL 8.0 structured binary vector storage via Spring Data JPA (`LONGBLOB` packed big-endian IEEE-754 `float32` using `FloatVectorBinaryConverter`), stored in the `document_embeddings` table.
- **Why:**
  - The local project targets MySQL 8.0 (`8.0.46`), which does not provide a native `VECTOR` SQL column type (introduced only in MySQL 9.0 HeatWave/Enterprise).
  - Packing `float[]` into IEEE-754 big-endian `byte[]` (`4 bytes * dimensions`) avoids unstructured comma/JSON text storage, reduces storage size (~3 KB per 768-dim chunk), preserves exact floating-point fidelity, and integrates cleanly with Hibernate `ddl-auto=update` without introducing an external vector database container for local development.
- **Database Schema (`document_embeddings`):**
  - `id` (`BIGINT` PK)
  - `source_type` (`RESUME` or `JOB`)
  - `source_id` (`resumeId` or `jobId`)
  - `candidate_id` (nullable `BIGINT`, set for candidate-linked resumes)
  - `chunk_index` / `chunk_total` (0-based chunk order and total count; unique constraint `uk_doc_embedding_source_chunk` on `(source_type, source_id, chunk_index)`)
  - `chunk_text` (`LONGTEXT`)
  - `content_hash` (`VARCHAR(64)` SHA-256 hex digest for deduplication and change detection)
  - `model_name`, `dimensions`, `vector_norm` (precomputed L2 Euclidean norm)
  - `embedding_vector` (`LONGBLOB` binary float32 vector)
  - `source_title`, `created_at`, `updated_at`

---

## 3. Chunking Strategy
- Uses Spring AI's `TokenTextSplitter` with configurable token window and overlap:
  - `chunk-size = 350` tokens (default)
  - `chunk-overlap = 50` tokens (default)
  - `max-chunks-per-document = 100` (default)
- Minimum chunk size guards (`minChunkSizeChars = 1`, `minChunkLengthToEmbed = 1`) plus a fallback ensure short or boundary segments are never dropped.
- Every chunk preserves source metadata (`sourceType`, `sourceId`, `candidateId`, `sourceTitle`, `chunkIndex`, `chunkTotal`).

---

## 4. Configuration Properties & Environment Variables
Configured in `src/main/resources/application.properties` (reusing existing `spring.ai.ollama.base-url=http://localhost:11434`):

| Property | Default | Environment Variable |
|---|---|---|
| `spring.ai.ollama.embedding.model` | `nomic-embed-text` | `OLLAMA_EMBEDDING_MODEL` |
| `spring.ai.ollama.embedding.truncate` | `true` | `OLLAMA_EMBEDDING_TRUNCATE` |
| `intellihire.embeddings.chunk-size` | `350` | `EMBEDDING_CHUNK_SIZE` |
| `intellihire.embeddings.chunk-overlap` | `50` | `EMBEDDING_CHUNK_OVERLAP` |
| `intellihire.embeddings.max-chunks-per-document` | `100` | `EMBEDDING_MAX_CHUNKS` |

---

## 5. Synchronization & Security
- **Resume lifecycle:** `ResumeService.uploadResume` and `saveResume` refresh resume embeddings safely; `deleteResume` removes stored embedding chunks; `CandidateService.linkResumeToCandidate` / `unlinkResumeFromCandidate` updates `candidate_id` metadata.
- **Job lifecycle:** `JobDescriptionService.createJob` and `updateJob` refresh job embeddings from `jobTitle`, `companyName`, `location`, `experienceRequired`, `requiredSkills`, and `jobDescription`; `deleteJob` deletes stored chunks.
- **Security:** Internal vectors (`float[]` / `byte[]`) are never exposed over REST APIs. Metadata-only endpoints (`/api/embeddings/resumes/{id}/sync`, `/api/embeddings/jobs/{id}/sync`, `/api/embeddings/status`) enforce JWT authentication and ownership checks.
