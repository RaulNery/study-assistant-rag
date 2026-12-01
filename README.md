# Study Assistant RAG

[![CI](https://github.com/RaulNery/study-assistant-rag/actions/workflows/ci.yml/badge.svg)](https://github.com/RaulNery/study-assistant-rag/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4-6DB33F)
![Spring AI 2](https://img.shields.io/badge/Spring%20AI-2-6DB33F)
![License: MIT](https://img.shields.io/badge/License-MIT-blue)

Study assistant that answers questions about your PDFs using RAG (Retrieval-Augmented Generation), running 100% locally with Java, Spring AI, Ollama and PostgreSQL with pgvector. No data leaves your machine and there are no API costs.

Every answer cites the file and page it came from. When your documents do not cover a question, the assistant says so instead of making up an answer.

## Demo

Upload a PDF, then ask about it:

```bash
curl -F "file=@redes.pdf" http://localhost:8080/api/documents
```

```json
{"fileName": "redes.pdf", "pages": 4, "chunks": 6}
```

```bash
curl -X POST http://localhost:8080/api/chat \
  -H "Content-Type: application/json" \
  -d '{"question": "Quando devo usar UDP em vez de TCP?"}'
```

```json
{
  "answer": "Deve-se usar UDP em vez de TCP quando a baixa latência é mais importante do que a entrega garantida. Exemplos comuns incluem: ...",
  "sources": [
    {"fileName": "redes.pdf", "page": 4, "score": 0.77},
    {"fileName": "redes.pdf", "page": 3, "score": 0.71},
    {"fileName": "redes.pdf", "page": 1, "score": 0.61},
    {"fileName": "redes.pdf", "page": 2, "score": 0.59}
  ]
}
```

A question outside the documents gets an honest answer, with no sources. The model is not called, so it comes back in about 100 ms:

```json
{
  "answer": "Não encontrei essa informação nos seus documentos. Envie um PDF sobre o assunto em /api/documents e pergunte de novo.",
  "sources": []
}
```

These are real responses from a 4-page study handout about TCP and UDP.

## Architecture

```mermaid
flowchart TB
    subgraph ingestion ["Ingestão: POST /api/documents"]
        pdf["Upload do PDF"] --> read["Leitura página por página<br/>PagePdfDocumentReader"]
        read --> split["Divisão em pedaços de cerca de 500 tokens<br/>TokenTextSplitter"]
        split --> embedChunks["Embedding de cada pedaço<br/>bge-m3 no Ollama"]
        embedChunks --> store[("PostgreSQL + pgvector<br/>vetor, texto, arquivo e página")]
    end

    subgraph answering ["Perguntas: POST /api/chat"]
        question["Pergunta"] --> embedQuestion["Embedding da pergunta<br/>bge-m3 no Ollama"]
        embedQuestion --> search["Busca dos pedaços mais parecidos<br/>similaridade de cosseno, top 4"]
        store -.-> search
        search -->|"nenhum pedaço acima do limite"| notFound["Resposta: não encontrei nos seus documentos"]
        search -->|"pedaços relevantes"| generate["qwen2.5:3b responde<br/>usando só esses pedaços"]
        generate --> response["Resposta + fontes<br/>arquivo, página e score"]
    end
```

### Ingestion (`POST /api/documents`)

1. `PagePdfDocumentReader` reads the PDF page by page and records the file name and page number of each page.
2. `TokenTextSplitter` splits the text into chunks of about 500 tokens.
3. The `bge-m3` model turns each chunk into a 1024-dimension vector (embedding).
4. The chunks, their vectors and their metadata are stored in PostgreSQL with pgvector (HNSW index, cosine distance).

Uploading a file with the same name again replaces its previous chunks in a single transaction. Invalid uploads (empty file, not a PDF, unreadable PDF or a scanned PDF without text) return `400 Bad Request` with an [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) Problem Details body.

### Question answering (`POST /api/chat`)

1. The question is embedded with `bge-m3`.
2. pgvector returns the most similar chunks (top 4 by default) above a similarity threshold.
3. If no chunk passes the threshold, the API answers that the information was not found, without calling the model.
4. Otherwise, the chunks are numbered with their file and page and sent to `qwen2.5:3b` together with the question. The system prompt tells the model to answer in Portuguese using only that context.
5. The response returns the answer and the sources (file, page and similarity score), taken from the chunk metadata.

## Tech stack

- Java 21 and Spring Boot 4
- Spring AI 2 (ChatClient, PDF reader, token text splitter and pgvector vector store)
- Ollama, with the `qwen2.5:3b` chat model and the `bge-m3` embedding model
- PostgreSQL with the pgvector extension
- Docker Compose
- JUnit 5, Mockito, MockMvc and Testcontainers
- GitHub Actions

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

3. Upload a PDF and ask questions as shown in the [demo](#demo).

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/documents` | Uploads a PDF (multipart field `file`, up to 20 MB) and stores its chunks |
| `POST` | `/api/chat` | Answers a question (`{"question": "..."}`) with the sources used |
| `GET` | `/actuator/health` | Application health |

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `OLLAMA_BASE_URL` | `http://localhost:11435` | Ollama address. Use `http://localhost:11434` for a locally installed Ollama. |
| `CHAT_MODEL` | `qwen2.5:3b` | Chat model |
| `EMBEDDING_MODEL` | `bge-m3` | Embedding model. If you change it, adjust `dimensions` in `application.yaml`. |
| `DB_URL` | `jdbc:postgresql://localhost:5433/study_assistant` | PostgreSQL connection |
| `RAG_TOP_K` | `4` | Maximum number of chunks sent to the model as context |
| `RAG_SIMILARITY_THRESHOLD` | `0.45` | Minimum similarity (0 to 1) for a chunk to be used. Lower it if relevant questions return "not found". |

## Tests

```bash
./mvnw test
```

- **Unit tests** cover the RAG logic (retrieval settings, prompt with numbered sources, the "not found" path and one source per page) and the PDF ingestion (metadata, replacement of old chunks and invalid files).
- **Web layer tests** use MockMvc to check the HTTP contract, validation and Problem Details errors.
- **Integration test** uploads a real PDF and asks questions against PostgreSQL with pgvector started by Testcontainers. The Ollama models are replaced by deterministic fakes, so it runs in seconds and needs no model downloads. It is skipped when Docker is not available.

GitHub Actions runs the whole suite on every push to `main` and on pull requests.

## Project structure

```text
src/main/java/io/github/raulnery/studyassistant
├── StudyAssistantApplication.java
├── chat/        POST /api/chat: retrieval, prompt and answer with sources
├── document/    POST /api/documents: PDF reading, chunking and storage
└── web/         Error responses as RFC 9457 Problem Details
```

## Roadmap

- [x] **Step 1:** project setup, Docker Compose with pgvector and Ollama, and chat endpoint
- [x] **Step 2:** PDF ingestion (chunking, embeddings and storage in pgvector)
- [x] **Step 3:** RAG answers citing the file and page behind each answer
- [x] **Step 4:** integration tests with Testcontainers, error handling and CI with GitHub Actions
- [x] **Step 5:** final documentation with architecture and a demo

Ideas for next steps: streaming answers, OCR for scanned PDFs, a simple web interface and an MCP server that exposes the assistant to AI clients.

## License

[MIT](LICENSE)