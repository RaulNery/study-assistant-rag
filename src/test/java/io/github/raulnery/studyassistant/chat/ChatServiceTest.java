package io.github.raulnery.studyassistant.chat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatServiceTest {

    @Test
    void shouldReturnTheModelAnswer() {
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.defaultSystem(ChatService.SYSTEM_PROMPT)).thenReturn(builder);
        when(builder.build()).thenReturn(chatClient);
        when(chatClient.prompt().user("O que é RAG?").call().content())
                .thenReturn("RAG é uma técnica que busca trechos relevantes antes de gerar a resposta.");

        ChatService service = new ChatService(builder);

        assertThat(service.answer("O que é RAG?"))
                .isEqualTo("RAG é uma técnica que busca trechos relevantes antes de gerar a resposta.");
    }

    @Test
    void shouldConfigureTheSystemPromptInPortuguese() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.defaultSystem(ChatService.SYSTEM_PROMPT)).thenReturn(builder);
        when(builder.build()).thenReturn(mock(ChatClient.class));

        new ChatService(builder);

        verify(builder).defaultSystem(ChatService.SYSTEM_PROMPT);
        assertThat(ChatService.SYSTEM_PROMPT).contains("português do Brasil");
    }
}
