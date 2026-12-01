package io.github.raulnery.studyassistant.chat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

/**
 * Answers questions with RAG (Retrieval-Augmented Generation).
 *
 * <p>The question is embedded and compared with the stored chunks in pgvector. The most similar
 * chunks are sent to the local language model (Ollama) as context, and the model is instructed
 * to answer using only that context. The answer comes back with the file and page of each chunk
 * used. If no chunk is similar enough, the model is not called, so it cannot make up an answer.
 */
@Service
public class ChatService {

    static final String SYSTEM_PROMPT = """
            Você é um assistente de estudos. Responda sempre em português do Brasil,
            de forma clara, objetiva e didática.
            Use somente as informações do contexto enviado junto com a pergunta.
            Se o contexto não tiver a resposta, diga que não encontrou essa informação
            nos documentos. Não invente informações.
            """;

    static final String NO_CONTEXT_ANSWER = "Não encontrei essa informação nos seus documentos. "
            + "Envie um PDF sobre o assunto em /api/documents e pergunte de novo.";

    private final ChatClient chatClient;

    private final VectorStore vectorStore;

    private final RagProperties ragProperties;

    public ChatService(ChatClient.Builder chatClientBuilder, VectorStore vectorStore, RagProperties ragProperties) {
        this.chatClient = chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .build();
        this.vectorStore = vectorStore;
        this.ragProperties = ragProperties;
    }

    public ChatResponse answer(String question) {
        List<Document> chunks = vectorStore.similaritySearch(SearchRequest.builder()
                .query(question)
                .topK(ragProperties.topK())
                .similarityThreshold(ragProperties.similarityThreshold())
                .build());

        if (chunks.isEmpty()) {
            return new ChatResponse(NO_CONTEXT_ANSWER, List.of());
        }

        String answer = chatClient.prompt()
                .user(buildUserMessage(question, chunks))
                .call()
                .content();
        return new ChatResponse(Objects.requireNonNullElse(answer, ""), toSources(chunks));
    }

    /**
     * Builds the message sent to the model: the numbered chunks, each with its file and page,
     * followed by the question.
     */
    static String buildUserMessage(String question, List<Document> chunks) {
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            context.append("[%d] %s, página %s\n%s\n\n".formatted(i + 1, fileName(chunk), page(chunk), chunk.getText()));
        }
        return """
                Contexto:
                %s\
                Pergunta: %s

                Responda usando somente o contexto acima.""".formatted(context, question);
    }

    /** Several chunks can come from the same page: keeps one source per page, in relevance order. */
    private static List<Source> toSources(List<Document> chunks) {
        Map<String, Source> sources = new LinkedHashMap<>();
        for (Document chunk : chunks) {
            Source source = new Source(fileName(chunk), page(chunk), roundedScore(chunk));
            sources.putIfAbsent(source.fileName() + "#" + source.page(), source);
        }
        return List.copyOf(sources.values());
    }

    private static String fileName(Document chunk) {
        return String.valueOf(chunk.getMetadata().getOrDefault(PagePdfDocumentReader.METADATA_FILE_NAME, "unknown"));
    }

    private static Integer page(Document chunk) {
        return chunk.getMetadata().get(PagePdfDocumentReader.METADATA_START_PAGE_NUMBER) instanceof Number page
                ? page.intValue()
                : null;
    }

    private static Double roundedScore(Document chunk) {
        Double score = chunk.getScore();
        return score == null ? null : Math.round(score * 100) / 100.0;
    }
}
