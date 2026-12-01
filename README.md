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

3. Ask a question:

   ```bash
   curl -X POST http://localhost:8080/api/chat \
     -H "Content-Type: application/json" \
     -d '{"question": "O que é RAG?"}'
   ```

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `OLLAMA_BASE_URL` | `http://localhost:11435` | Ollama address. Use `http://localhost:11434` for a locally installed Ollama. |
| `CHAT_MODEL` | `qwen2.5:3b` | Chat model |
| `EMBEDDING_MODEL` | `bge-m3` | Embedding model. If you change it, adjust `dimensions` in `application.yaml`. |
| `DB_URL` | `jdbc:postgresql://localhost:5433/study_assistant` | PostgreSQL connection |

## Roadmap

- [x] **Step 1:** project setup, Docker Compose with pgvector and Ollama, and chat endpoint
- [ ] **Step 2:** PDF ingestion (chunking, embeddings and storage in pgvector)
- [ ] **Step 3:** RAG answers citing the file and page behind each answer
- [ ] **Step 4:** integration tests with Testcontainers, error handling and CI with GitHub Actions
- [ ] **Step 5:** final documentation with architecture and a demo

## License

[MIT](LICENSE)
