package io.github.raulnery.studyassistant.chat;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Retrieval settings used to answer questions.
 *
 * @param topK                maximum number of chunks sent to the model as context
 * @param similarityThreshold minimum similarity, from 0 to 1, for a chunk to be used
 */
@ConfigurationProperties("study-assistant.rag")
public record RagProperties(
        @DefaultValue("4") int topK,
        @DefaultValue("0.45") double similarityThreshold) {
}
