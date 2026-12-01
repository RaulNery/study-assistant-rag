package io.github.raulnery.studyassistant.document;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class DocumentIngestionServiceTest {

    private static final String PDF = "application/pdf";

    @Mock
    private VectorStore vectorStore;

    @Captor
    private ArgumentCaptor<List<Document>> chunksCaptor;

    private DocumentIngestionService service;

    @BeforeEach
    void setUp() {
        service = new DocumentIngestionService(vectorStore);
    }

    @Test
    void shouldStoreChunksWithFileNameAndPageNumber() throws IOException {
        IngestionResult result = service.ingest(pdf("study-notes.pdf"));

        verify(vectorStore).add(chunksCaptor.capture());
        List<Document> chunks = chunksCaptor.getValue();

        assertThat(result.fileName()).isEqualTo("study-notes.pdf");
        assertThat(result.pages()).isEqualTo(2);
        assertThat(result.chunks()).isEqualTo(chunks.size());
        assertThat(chunks).allSatisfy(chunk ->
                assertThat(chunk.getMetadata()).containsEntry("file_name", "study-notes.pdf"));
        assertThat(chunks).anySatisfy(chunk -> {
            assertThat(chunk.getMetadata()).containsEntry("page_number", 1);
            assertThat(chunk.getText()).contains("RAG");
        });
        assertThat(chunks).anySatisfy(chunk -> {
            assertThat(chunk.getMetadata()).containsEntry("page_number", 2);
            assertThat(chunk.getText()).contains("pgvector");
        });
    }

    @Test
    void shouldReplaceThePreviousChunksOfTheSameFile() throws IOException {
        service.ingest(pdf("study-notes.pdf"));

        Filter.Expression sameFile = new FilterExpressionBuilder().eq("file_name", "study-notes.pdf").build();
        InOrder inOrder = inOrder(vectorStore);
        inOrder.verify(vectorStore).delete(sameFile);
        inOrder.verify(vectorStore).add(anyList());
    }

    @Test
    void shouldRejectAnEmptyFile() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.pdf", PDF, new byte[0]);

        assertThatThrownBy(() -> service.ingest(empty))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("empty");
        verifyNoInteractions(vectorStore);
    }

    @Test
    void shouldRejectFilesThatAreNotPdf() {
        MockMultipartFile text = new MockMultipartFile("file", "notes.txt", "text/plain", "my notes".getBytes());

        assertThatThrownBy(() -> service.ingest(text))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("Only PDF");
        verifyNoInteractions(vectorStore);
    }

    @Test
    void shouldRejectACorruptedPdf() {
        MockMultipartFile corrupted = new MockMultipartFile("file", "broken.pdf", PDF, "not a real pdf".getBytes());

        assertThatThrownBy(() -> service.ingest(corrupted))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("could not be read");
        verifyNoInteractions(vectorStore);
    }

    @Test
    void shouldRejectAPdfWithoutText() throws IOException {
        MockMultipartFile blank = pdf("blank.pdf");

        assertThatThrownBy(() -> service.ingest(blank))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("No text");
        verifyNoInteractions(vectorStore);
    }

    private static MockMultipartFile pdf(String name) throws IOException {
        try (InputStream content = new ClassPathResource("pdfs/" + name).getInputStream()) {
            return new MockMultipartFile("file", name, PDF, content);
        }
    }
}
