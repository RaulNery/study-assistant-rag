package io.github.raulnery.studyassistant.document;

import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Turns an uploaded PDF into searchable chunks.
 *
 * <p>The PDF is read page by page, the text is split into chunks and the chunks are stored in
 * pgvector, which embeds each one with the embedding model (bge-m3). Every chunk keeps the file
 * name and the page number, so answers can cite their sources.
 */
@Service
public class DocumentIngestionService {

    /** Chunk size in tokens: small enough for precise retrieval, big enough to keep context. */
    static final int CHUNK_SIZE_TOKENS = 500;

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final VectorStore vectorStore;

    private final TokenTextSplitter splitter = TokenTextSplitter.builder()
            .withChunkSize(CHUNK_SIZE_TOKENS)
            .build();

    public DocumentIngestionService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /**
     * Ingests a PDF. Uploading a file with the same name again replaces its previous chunks.
     * The replacement runs in a single transaction, so if embedding fails the old chunks are kept.
     *
     * @param file the uploaded PDF
     * @return how many pages and chunks were stored
     * @throws InvalidDocumentException if the file is empty, is not a PDF, cannot be read or has
     *                                  no extractable text
     */
    @Transactional
    public IngestionResult ingest(MultipartFile file) {
        String fileName = validate(file);

        List<Document> pages = readPages(file);
        if (pages.isEmpty()) {
            throw new InvalidDocumentException(
                    "No text could be extracted from the PDF. Scanned documents (images) are not supported.");
        }
        List<Document> chunks = splitter.apply(pages);

        vectorStore.delete(new FilterExpressionBuilder()
                .eq(PagePdfDocumentReader.METADATA_FILE_NAME, fileName)
                .build());
        vectorStore.add(chunks);

        log.info("Ingested {}: {} pages, {} chunks", fileName, pages.size(), chunks.size());
        return new IngestionResult(fileName, pages.size(), chunks.size());
    }

    private static String validate(MultipartFile file) {
        if (file.isEmpty()) {
            throw new InvalidDocumentException("The file is empty.");
        }
        String fileName = file.getOriginalFilename();
        if (!StringUtils.hasText(fileName) || !fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new InvalidDocumentException("Only PDF files are supported.");
        }
        return fileName;
    }

    private static List<Document> readPages(MultipartFile file) {
        try {
            // The resource name becomes the "file_name" metadata of every page
            return new PagePdfDocumentReader(file.getResource()).get();
        } catch (RuntimeException ex) {
            throw new InvalidDocumentException("The PDF could not be read. Check that the file is a valid PDF.", ex);
        }
    }
}
