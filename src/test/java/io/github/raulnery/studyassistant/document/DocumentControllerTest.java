package io.github.raulnery.studyassistant.document;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DocumentIngestionService ingestionService;

    @Test
    void shouldReturnCreatedWithTheIngestionSummary() throws Exception {
        given(ingestionService.ingest(any())).willReturn(new IngestionResult("notes.pdf", 3, 7));

        mockMvc.perform(multipart("/api/documents").file(pdfFile()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("notes.pdf"))
                .andExpect(jsonPath("$.pages").value(3))
                .andExpect(jsonPath("$.chunks").value(7));
    }

    @Test
    void shouldReturnProblemDetailWhenTheDocumentIsInvalid() throws Exception {
        given(ingestionService.ingest(any())).willThrow(new InvalidDocumentException("Only PDF files are supported."));

        mockMvc.perform(multipart("/api/documents").file(pdfFile()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid document"))
                .andExpect(jsonPath("$.detail").value("Only PDF files are supported."));
    }

    @Test
    void shouldReturnBadRequestWhenTheFileIsMissing() throws Exception {
        mockMvc.perform(multipart("/api/documents"))
                .andExpect(status().isBadRequest());
    }

    private static MockMultipartFile pdfFile() {
        return new MockMultipartFile("file", "notes.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[] {1, 2, 3});
    }
}
