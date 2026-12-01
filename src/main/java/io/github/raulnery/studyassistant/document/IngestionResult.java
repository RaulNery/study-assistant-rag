package io.github.raulnery.studyassistant.document;

/**
 * Summary of an ingested PDF.
 *
 * @param fileName original name of the uploaded file
 * @param pages number of pages with extractable text
 * @param chunks number of chunks stored in the vector store
 */
public record IngestionResult(String fileName, int pages, int chunks) {
}
