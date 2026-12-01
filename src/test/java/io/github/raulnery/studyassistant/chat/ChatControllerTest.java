package io.github.raulnery.studyassistant.chat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatService chatService;

    @Test
    void shouldReturnTheAnswerWithItsSources() throws Exception {
        given(chatService.answer("O que faz o TCP?")).willReturn(new ChatResponse(
                "O TCP garante a entrega dos pacotes.", List.of(new Source("redes.pdf", 3, 0.82))));

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"O que faz o TCP?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("O TCP garante a entrega dos pacotes."))
                .andExpect(jsonPath("$.sources[0].fileName").value("redes.pdf"))
                .andExpect(jsonPath("$.sources[0].page").value(3))
                .andExpect(jsonPath("$.sources[0].score").value(0.82));
    }

    @Test
    void shouldRejectABlankQuestion() throws Exception {
        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \" \"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(chatService);
    }
}
