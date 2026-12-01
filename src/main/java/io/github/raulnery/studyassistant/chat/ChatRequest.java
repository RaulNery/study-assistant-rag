package io.github.raulnery.studyassistant.chat;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(@NotBlank String question) {
}
