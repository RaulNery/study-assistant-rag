package io.github.raulnery.studyassistant;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test of upload and question answering against a real PostgreSQL with pgvector,
 * started by Testcontainers. The Ollama models are replaced by deterministic fakes, so the test
 * is fast and needs no model downloads. It is skipped when Docker is not available.
 */
@SpringBootTest(properties = {
        "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none",
        "study-assistant.rag.similarity-threshold=0.1"
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class StudyAssistantIntegrationTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("pgvector/pgvector:pg17");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearVectorStore() {
        jdbcTemplate.update("DELETE FROM vector_store");
    }

    @Test
    void shouldAnswerWithTheFileAndPageOfTheRelevantExcerpt() throws Exception {
        upload("study-notes.pdf")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pages").value(2));

        ask("Como o pgvector armazena os vetores?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(FixedAnswerChatModel.ANSWER))
                .andExpect(jsonPath("$.sources.length()").value(1))
                .andExpect(jsonPath("$.sources[0].fileName").value("study-notes.pdf"))
                .andExpect(jsonPath("$.sources[0].page").value(2));
    }

    @Test
    void shouldNotAnswerQuestionsThatTheDocumentsDoNotCover() throws Exception {
        upload("study-notes.pdf").andExpect(status().isCreated());

        ask("Quem ganhou a Copa do Mundo de futebol?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources").isEmpty());
    }

    @Test
    void shouldReplaceTheChunksWhenTheSameFileIsUploadedAgain() throws Exception {
        upload("study-notes.pdf").andExpect(status().isCreated());
        int chunksAfterFirstUpload = countChunks("study-notes.pdf");

        upload("study-notes.pdf").andExpect(status().isCreated());

        assertThat(chunksAfterFirstUpload).isPositive();
        assertThat(countChunks("study-notes.pdf")).isEqualTo(chunksAfterFirstUpload);
    }

    private ResultActions upload(String fileName) throws Exception {
        MockMultipartFile file;
        try (InputStream content = new ClassPathResource("pdfs/" + fileName).getInputStream()) {
            file = new MockMultipartFile("file", fileName, MediaType.APPLICATION_PDF_VALUE, content);
        }
        return mockMvc.perform(multipart("/api/documents").file(file));
    }

    private ResultActions ask(String question) throws Exception {
        return mockMvc.perform(post("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\": \"" + question + "\"}"));
    }

    private int countChunks(String fileName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM vector_store WHERE metadata->>'file_name' = ?", Integer.class, fileName);
        return count == null ? 0 : count;
    }

    @TestConfiguration
    static class FakeModels {

        @Bean
        EmbeddingModel embeddingModel() {
            return new WordEmbeddingModel();
        }

        @Bean
        ChatModel chatModel() {
            return new FixedAnswerChatModel();
        }
    }

    /**
     * Stand-in for bge-m3: every word longer than three letters gets its own dimension, so texts
     * that share words are similar and texts with no words in common are not.
     */
    static class WordEmbeddingModel implements EmbeddingModel {

        private static final int DIMENSIONS = 1024;

        private final Map<String, Integer> vocabulary = new ConcurrentHashMap<>();

        private final AtomicInteger nextIndex = new AtomicInteger();

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            List<String> texts = request.getInstructions();
            for (int i = 0; i < texts.size(); i++) {
                embeddings.add(new Embedding(toVector(texts.get(i)), i));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return toVector(String.valueOf(document.getText()));
        }

        private float[] toVector(String text) {
            float[] vector = new float[DIMENSIONS];
            for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
                if (word.length() > 3) {
                    vector[vocabulary.computeIfAbsent(word, w -> nextIndex.getAndIncrement() % (DIMENSIONS - 1))]++;
                }
            }
            // A small constant in the last dimension avoids zero vectors, which have no cosine similarity
            vector[DIMENSIONS - 1] = 0.001f;
            return vector;
        }
    }

    /** Stand-in for qwen2.5: always returns the same answer. */
    static class FixedAnswerChatModel implements ChatModel {

        static final String ANSWER = "Resposta gerada pelo modelo de teste.";

        @Override
        public ChatResponse call(Prompt prompt) {
            return new ChatResponse(List.of(new Generation(new AssistantMessage(ANSWER))));
        }
    }
}
