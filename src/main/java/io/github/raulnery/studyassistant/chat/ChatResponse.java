package io.github.raulnery.studyassistant.chat;

import java.util.List;

/**
 * Answer to a question, with the document excerpts it was based on.
 *
 * @param answer  the model's answer
 * @param sources file and page of each excerpt used, most relevant first
 */
public record ChatResponse(String answer, List<Source> sources) {
}
