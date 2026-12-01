# Study Assistant RAG

Study assistant that answers questions about your PDFs using RAG (Retrieval-Augmented Generation), running 100% locally with Java, Spring AI, Ollama and PostgreSQL with pgvector. No data leaves your machine and there are no API costs.

> **Work in progress.** Follow the progress in the [roadmap](#roadmap).

## Tech stack

- Java 21 and Spring Boot 4
- Spring AI 2 (ChatClient, embeddings and vector store)
- Ollama, with the `qwen2.5:3b` chat model and the `bge-m3` embedding model
- PostgreSQL with the pgvector extension
- Docker Compose

## Getting started

Prerequisites: Java 21 and Docker.

1. Start the database and Ollama:

   ```bash
   docker compose up -d
   ```

2. Run the application:

   ```bash
   ./mvnw spring-boot:run
   ```

   On the first run, the application downloads the models in Ollama (about 3 GB), which may take a few minutes.

3. Upload a PDF:

   ```bash
   curl -F "file=@notes.pdf" http://localhost:8080/api/documents
   ```

   The response shows how many pages and chunks were stored:

   ```json
   {"fileName": "notes.pdf", "pages": 12, "chunks": 31}
   ```

   Uploading a file with the same name again replaces its previous chunks.

4. Ask a question:

   ```bash
   curl -X POST http://localhost:8080/api/chat \
     -H "Content-Type: application/json" \
     -d '{"question": "O que é RAG?"}'
   ```

## How it works

### Ingestion (`POST /api/documents`)

1. `PagePdfDocumentReader` reads the PDF page by page and records the file name and page number of each page.
2. `TokenTextSplitter` splits the text into chunks of about 500 tokens.
3. The `bge-m3` model turns each chunk into a 1024-dimension vector (embedding).
4. The chunks, their vectors and their metadata are stored in PostgreSQL with pgvector (HNSW index, cosine distance).

Invalid uploads (empty file, not a PDF, unreadable PDF or a scanned PDF without text) return `400 Bad Request` with an [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) Problem Details body.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `OLLAMA_BASE_URL` | `http://localhost:11435` | Ollama address. Use `http://localhost:11434` for a locally installed Ollama. |
| `CHAT_MODEL` | `qwen2.5:3b` | Chat model |
| `EMBEDDING_MODEL` | `bge-m3` | Embedding model. If you change it, adjust `dimensions` in `application.yaml`. |
| `DB_URL` | `jdbc:postgresql://localhost:5433/study_assistant` | PostgreSQL connection |

## Roadmap

- [x] **Step 1:** project setup, Docker Compose with pgvector and Ollama, and chat endpoint
- [x] **Step 2:** PDF ingestion (chunking, embeddings and storage in pgvector)
- [ ] **Step 3:** RAG answers citing the file and page behind each answer
- [ ] **Step 4:** integration tests with Testcontainers, error handling and CI with GitHub Actions
- [ ] **Step 5:** final documentation with architecture and a demo

## License

[MIT](LICENSE)
