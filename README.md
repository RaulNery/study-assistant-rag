# Study Assistant RAG

**Português** | [English](README.en.md)

[![CI](https://github.com/RaulNery/study-assistant-rag/actions/workflows/ci.yml/badge.svg)](https://github.com/RaulNery/study-assistant-rag/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4-6DB33F)
![Spring AI 2](https://img.shields.io/badge/Spring%20AI-2-6DB33F)
![Licença: MIT](https://img.shields.io/badge/Licen%C3%A7a-MIT-blue)

Assistente de estudos que responde perguntas sobre os seus PDFs usando RAG (Retrieval-Augmented Generation), rodando 100% local com Java, Spring AI, Ollama e PostgreSQL com pgvector. Nenhum dado sai da sua máquina e não há custo de API.

Cada resposta cita o arquivo e a página de onde veio. Quando os seus documentos não cobrem uma pergunta, o assistente avisa que não encontrou a informação em vez de inventar uma resposta.

## Demonstração

Envie um PDF e depois faça perguntas sobre ele:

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

Uma pergunta fora dos documentos recebe uma resposta honesta, sem fontes. Como o modelo nem é chamado, a resposta volta em cerca de 100 ms:

```json
{
  "answer": "Não encontrei essa informação nos seus documentos. Envie um PDF sobre o assunto em /api/documents e pergunte de novo.",
  "sources": []
}
```

Essas são respostas reais, geradas a partir de uma apostila de 4 páginas sobre TCP e UDP.

## Arquitetura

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

### Ingestão (`POST /api/documents`)

1. O `PagePdfDocumentReader` lê o PDF página por página e registra o nome do arquivo e o número de cada página.
2. O `TokenTextSplitter` divide o texto em pedaços (chunks) de cerca de 500 tokens.
3. O modelo `bge-m3` transforma cada pedaço em um vetor de 1024 dimensões (embedding).
4. Os pedaços, os vetores e os metadados são salvos no PostgreSQL com pgvector (índice HNSW, distância de cosseno).

Enviar de novo um arquivo com o mesmo nome substitui os pedaços anteriores dele, em uma única transação. Uploads inválidos (arquivo vazio, arquivo que não é PDF, PDF ilegível ou PDF escaneado sem texto) retornam `400 Bad Request` com um corpo no formato Problem Details da [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457).

### Perguntas (`POST /api/chat`)

1. A pergunta é transformada em vetor com o `bge-m3`.
2. O pgvector retorna os pedaços mais parecidos (até 4, por padrão) que estejam acima de um limite de similaridade.
3. Se nenhum pedaço passar do limite, a API responde que a informação não foi encontrada, sem chamar o modelo.
4. Caso contrário, os pedaços são numerados com o arquivo e a página e enviados ao `qwen2.5:3b` junto com a pergunta. O prompt de sistema instrui o modelo a responder em português usando somente esse contexto.
5. A resposta traz o texto e as fontes (arquivo, página e score de similaridade), tiradas dos metadados de cada pedaço.

## Tecnologias

- Java 21 e Spring Boot 4
- Spring AI 2 (ChatClient, leitor de PDF, divisor de texto por tokens e vector store do pgvector)
- Ollama, com o modelo de chat `qwen2.5:3b` e o modelo de embeddings `bge-m3`
- PostgreSQL com a extensão pgvector
- Docker Compose
- JUnit 5, Mockito, MockMvc e Testcontainers
- GitHub Actions

## Como executar

Pré-requisitos: Java 21 e Docker.

1. Suba o banco de dados e o Ollama:

   ```bash
   docker compose up -d
   ```

2. Rode a aplicação:

   ```bash
   ./mvnw spring-boot:run
   ```

   Na primeira execução, a aplicação baixa os modelos no Ollama (cerca de 3 GB), o que pode levar alguns minutos.

3. Envie um PDF e faça perguntas como na [demonstração](#demonstração).

## API

| Método | Caminho | Descrição |
|---|---|---|
| `POST` | `/api/documents` | Envia um PDF (campo multipart `file`, até 20 MB) e salva os pedaços dele |
| `POST` | `/api/chat` | Responde a uma pergunta (`{"question": "..."}`) com as fontes usadas |
| `GET` | `/actuator/health` | Saúde da aplicação |

## Configuração

| Variável | Padrão | Para que serve |
|---|---|---|
| `OLLAMA_BASE_URL` | `http://localhost:11435` | Endereço do Ollama. Use `http://localhost:11434` para um Ollama instalado direto na máquina. |
| `CHAT_MODEL` | `qwen2.5:3b` | Modelo de chat |
| `EMBEDDING_MODEL` | `bge-m3` | Modelo de embeddings. Se trocar, ajuste o `dimensions` no `application.yaml`. |
| `DB_URL` | `jdbc:postgresql://localhost:5433/study_assistant` | Conexão com o PostgreSQL |
| `RAG_TOP_K` | `4` | Número máximo de pedaços enviados ao modelo como contexto |
| `RAG_SIMILARITY_THRESHOLD` | `0.45` | Similaridade mínima (de 0 a 1) para um pedaço ser usado. Diminua se perguntas relevantes retornarem "não encontrei". |

## Testes

```bash
./mvnw test
```

- **Testes unitários** cobrem a lógica de RAG (configuração da busca, prompt com fontes numeradas, o caminho do "não encontrei" e uma fonte por página) e a ingestão de PDF (metadados, substituição dos pedaços antigos e arquivos inválidos).
- **Testes da camada web** usam MockMvc para verificar o contrato HTTP, a validação e os erros no formato Problem Details.
- **Teste de integração** envia um PDF real e faz perguntas contra um PostgreSQL com pgvector iniciado pelo Testcontainers. Os modelos do Ollama são substituídos por versões falsas e determinísticas, então o teste roda em segundos e não precisa baixar modelos. Ele é ignorado quando o Docker não está disponível.

O GitHub Actions roda todos os testes a cada push na `main` e em pull requests.

## Estrutura do projeto

```text
src/main/java/io/github/raulnery/studyassistant
├── StudyAssistantApplication.java
├── chat/        POST /api/chat: busca, prompt e resposta com fontes
├── document/    POST /api/documents: leitura do PDF, divisão em pedaços e armazenamento
└── web/         Respostas de erro no formato Problem Details (RFC 9457)
```

## Roteiro

- [x] **Etapa 1:** configuração do projeto, Docker Compose com pgvector e Ollama, e endpoint de chat
- [x] **Etapa 2:** ingestão de PDF (divisão em pedaços, embeddings e armazenamento no pgvector)
- [x] **Etapa 3:** respostas com RAG citando o arquivo e a página de cada resposta
- [x] **Etapa 4:** testes de integração com Testcontainers, tratamento de erros e CI com GitHub Actions
- [x] **Etapa 5:** documentação final com arquitetura e demonstração

Ideias para os próximos passos: respostas em streaming, OCR para PDFs escaneados, uma interface web simples e um servidor MCP que exponha o assistente para clientes de IA.

## Licença

[MIT](LICENSE)