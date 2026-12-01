package io.github.raulnery.studyassistant.chat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatServiceTest {

    private final ChatClient.Builder builder = mock(ChatClient.Builder.class);

    private final ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);

    private final VectorStore vectorStore = mock(VectorStore.class);

    private ChatService service;

    @BeforeEach
    void setUp() {
        when(builder.defaultSystem(ChatService.SYSTEM_PROMPT)).thenReturn(builder);
        when(builder.build()).thenReturn(chatClient);
        service = new ChatService(builder, vectorStore, new RagProperties(4, 0.45));
    }

    @Test
    void shouldAnswerWithTheRetrievedChunksAsSources() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                chunk("TCP garante a entrega dos pacotes.", "redes.pdf", 3, 0.823),
                chunk("O UDP não garante a entrega.", "redes.pdf", 5, 0.741)));
        when(chatClient.prompt().user(anyString()).call().content())
                .thenReturn("TCP é um protocolo que garante a entrega dos pacotes.");

        ChatResponse response = service.answer("O que é TCP?");

        assertThat(response.answer()).isEqualTo("TCP é um protocolo que garante a entrega dos pacotes.");
        assertThat(response.sources()).containsExactly(
                new Source("redes.pdf", 3, 0.82),
                new Source("redes.pdf", 5, 0.74));
    }

    @Test
    void shouldSearchWithTheConfiguredTopKAndThreshold() {
        service.answer("O que é TCP?");

        ArgumentCaptor<SearchRequest> request = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(request.capture());
        assertThat(request.getValue().getQuery()).isEqualTo("O que é TCP?");
        assertThat(request.getValue().getTopK()).isEqualTo(4);
        assertThat(request.getValue().getSimilarityThreshold()).isEqualTo(0.45);
    }

    @Test
    void shouldNotCallTheModelWhenNoChunkIsRelevant() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        ChatResponse response = service.answer("Qual é a capital da França?");

        assertThat(response.answer()).isEqualTo(ChatService.NO_CONTEXT_ANSWER);
        assertThat(response.sources()).isEmpty();
        verifyNoInteractions(chatClient);
    }

    @Test
    void shouldKeepOneSourcePerPage() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                chunk("Primeiro trecho da página 3.", "redes.pdf", 3, 0.9),
                chunk("Segundo trecho da página 3.", "redes.pdf", 3, 0.8)));
        when(chatClient.prompt().user(anyString()).call().content()).thenReturn("Resposta.");

        ChatResponse response = service.answer("O que tem na página 3?");

        assertThat(response.sources()).containsExactly(new Source("redes.pdf", 3, 0.9));
    }

    @Test
    void shouldNumberEachChunkWithItsFileAndPage() {
        String message = ChatService.buildUserMessage("O que é TCP?", List.of(
                chunk("TCP garante a entrega dos pacotes.", "redes.pdf", 3, 0.82),
                chunk("O UDP não garante a entrega.", "redes.pdf", 5, 0.74)));

        assertThat(message)
                .contains("[1] redes.pdf, página 3\nTCP garante a entrega dos pacotes.")
                .contains("[2] redes.pdf, página 5\nO UDP não garante a entrega.")
                .contains("Pergunta: O que é TCP?");
    }

    @Test
    void shouldConfigureTheSystemPromptInPortuguese() {
        verify(builder).defaultSystem(ChatService.SYSTEM_PROMPT);
        assertThat(ChatService.SYSTEM_PROMPT)
                .contains("português do Brasil")
                .contains("Não invente informações");
    }

    private static Document chunk(String text, String fileName, int page, double score) {
        Map<String, Object> metadata = Map.of("file_name", fileName, "page_number", page);
        return Document.builder().text(text).metadata(metadata).score(score).build();
    }
}
