package io.github.raulnery.studyassistant.chat;

/**
 * A document excerpt used to answer a question.
 *
 * @param fileName name of the PDF
 * @param page     page of the PDF where the excerpt is
 * @param score    similarity between the question and the excerpt, from 0 to 1
 */
public record Source(String fileName, Integer page, Double score) {
}
