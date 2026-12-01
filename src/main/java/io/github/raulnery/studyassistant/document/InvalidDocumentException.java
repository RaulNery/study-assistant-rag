package io.github.raulnery.studyassistant.document;

/**
 * Thrown when an uploaded file cannot be ingested: it is empty, is not a PDF, cannot be read or
 * has no extractable text.
 */
public class InvalidDocumentException extends RuntimeException {

    public InvalidDocumentException(String message) {
        super(message);
    }

    public InvalidDocumentException(String message, Throwable cause) {
        super(message, cause);
    }
}
