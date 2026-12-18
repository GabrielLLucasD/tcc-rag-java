package br.com.gabriellucas.tcc.rag.document.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import br.com.gabriellucas.tcc.rag.document.dto.ChunkResponse;
import br.com.gabriellucas.tcc.rag.document.dto.DocumentResponse;
import br.com.gabriellucas.tcc.rag.document.service.DocumentIngestionService;
import br.com.gabriellucas.tcc.rag.document.service.DocumentIngestionService.UploadResult;
import br.com.gabriellucas.tcc.rag.shared.error.GlobalExceptionHandler;
import br.com.gabriellucas.tcc.rag.shared.error.InvalidRequestException;
import br.com.gabriellucas.tcc.rag.shared.error.PayloadTooLargeException;
import br.com.gabriellucas.tcc.rag.shared.error.ResourceNotFoundException;
import br.com.gabriellucas.tcc.rag.shared.error.UnsupportedMediaTypeException;

/** Contrato HTTP da tarefa 04: status, corpo JSON e ProblemDetail dos erros. */
class DocumentControllerTest {

    private static final MockMultipartFile FILE = new MockMultipartFile("file", "guia.html",
            "text/html", "<html><body><p>Guia.</p></body></html>".getBytes(StandardCharsets.UTF_8));

    private final DocumentIngestionService service = mock(DocumentIngestionService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new DocumentController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void uploadReturns201WithContractBodyForNewDocument() throws Exception {
        when(service.upload(eq("astronomia"), any(), eq("https://exemplo.org/a"), eq("CC-BY-4.0")))
                .thenReturn(new UploadResult(
                        new DocumentResponse(UUID.randomUUID(), "astronomia", "guia.html",
                                "EXTRACTED", 3L, null), false));

        mockMvc.perform(multipart("/api/corpora/astronomia/documents")
                        .file(FILE)
                        .param("sourceUrl", "https://exemplo.org/a")
                        .param("license", "CC-BY-4.0"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.corpusId").value("astronomia"))
                .andExpect(jsonPath("$.filename").value("guia.html"))
                .andExpect(jsonPath("$.status").value("EXTRACTED"))
                .andExpect(jsonPath("$.chunkCount").value(3))
                .andExpect(jsonPath("$.errorMessage").doesNotExist());
    }

    @Test
    void uploadReturns200WithExistingDocumentOnDuplicate() throws Exception {
        when(service.upload(eq("astronomia"), any(), any(), any()))
                .thenReturn(new UploadResult(
                        new DocumentResponse(UUID.randomUUID(), "astronomia", "guia.html",
                                "EXTRACTED", 3L, null), true));

        mockMvc.perform(multipart("/api/corpora/astronomia/documents").file(FILE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXTRACTED"));
    }

    @Test
    void uploadReturns415ForUnsupportedMediaThroughProblemDetail() throws Exception {
        when(service.upload(anyString(), any(), any(), any()))
                .thenThrow(new UnsupportedMediaTypeException("Formato não aceito"));

        mockMvc.perform(multipart("/api/corpora/astronomia/documents").file(FILE))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.detail").value("Formato não aceito"))
                .andExpect(jsonPath("$.title").value("Unsupported Media Type"));
    }

    @Test
    void uploadReturns400ForInvalidInput() throws Exception {
        when(service.upload(anyString(), any(), any(), any()))
                .thenThrow(new InvalidRequestException("Informe o arquivo no campo file"));

        mockMvc.perform(multipart("/api/corpora/astronomia/documents").file(FILE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Informe o arquivo no campo file"));
    }

    @Test
    void uploadReturns404WhenCorpusDoesNotExist() throws Exception {
        when(service.upload(anyString(), any(), any(), any()))
                .thenThrow(new ResourceNotFoundException("Corpus não encontrado: sumiu"));

        mockMvc.perform(multipart("/api/corpora/sumiu/documents").file(FILE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Corpus não encontrado: sumiu"));
    }

    @Test
    void uploadReturns413WhenFileExceedsLimit() throws Exception {
        when(service.upload(anyString(), any(), any(), any()))
                .thenThrow(new PayloadTooLargeException("Arquivo excede o limite de 30 MB"));

        mockMvc.perform(multipart("/api/corpora/astronomia/documents").file(FILE))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.detail").value("Arquivo excede o limite de 30 MB"));
    }

    @Test
    void multipartResolverRejectionAlsoBecomes413ProblemDetail() throws Exception {
        when(service.upload(anyString(), any(), any(), any()))
                .thenThrow(new MaxUploadSizeExceededException(DocumentIngestionService.MAX_UPLOAD_BYTES));

        mockMvc.perform(multipart("/api/corpora/astronomia/documents").file(FILE))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.detail").value("Arquivo excede o limite de 30 MB."));
    }

    @Test
    void listReturnsDocumentsInContractShape() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.list("astronomia"))
                .thenReturn(List.of(new DocumentResponse(id, "astronomia", "a.pdf",
                        "FAILED", 0L, "Extração vazia")));

        mockMvc.perform(get("/api/corpora/astronomia/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].filename").value("a.pdf"))
                .andExpect(jsonPath("$[0].status").value("FAILED"))
                .andExpect(jsonPath("$[0].chunkCount").value(0))
                .andExpect(jsonPath("$[0].errorMessage").value("Extração vazia"));
    }

    @Test
    void chunksReturnsOrderedTrechosWithRealOrigin() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.listChunks(id)).thenReturn(List.of(
                new ChunkResponse(UUID.randomUUID(), 0, "Primeiro trecho.", 4, 1, 1, null),
                new ChunkResponse(UUID.randomUUID(), 1, "Segundo trecho.", 4, 2, 2, "Introdução")));

        mockMvc.perform(get("/api/documents/" + id + "/chunks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].ordinal").value(0))
                .andExpect(jsonPath("$[0].text").value("Primeiro trecho."))
                .andExpect(jsonPath("$[0].tokenCount").value(4))
                .andExpect(jsonPath("$[0].pageStart").value(1))
                .andExpect(jsonPath("$[0].pageEnd").value(1))
                .andExpect(jsonPath("$[0].section").doesNotExist())
                .andExpect(jsonPath("$[1].ordinal").value(1))
                .andExpect(jsonPath("$[1].section").value("Introdução"));
    }

    @Test
    void chunksReturns404ForUnknownDocument() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.listChunks(id))
                .thenThrow(new ResourceNotFoundException("Documento não encontrado: " + id));

        mockMvc.perform(get("/api/documents/" + id + "/chunks"))
                .andExpect(status().isNotFound());
    }
}
