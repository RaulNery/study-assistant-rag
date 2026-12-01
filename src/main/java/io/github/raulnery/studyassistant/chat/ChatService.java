package io.github.raulnery.studyassistant.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Sends questions to the local language model (Ollama) through Spring AI's ChatClient.
 */
@Service
public class ChatService {

    static final String SYSTEM_PROMPT = """
            Você é um assistente de estudos. Responda sempre em português do Brasil,
            de forma clara, objetiva e didática.
            """;

    private final ChatClient chatClient;

    public ChatService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .build();
    }

    public String answer(String question) {
        return chatClient.prompt()
                .user(question)
                .call()
                .content();
    }
}
