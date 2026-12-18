package br.com.gabriellucas.tcc.rag.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import br.com.gabriellucas.tcc.rag.document.entity.Document;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentStatus;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentChunkRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.testsupport.TestPdfs;
import br.com.gabriellucas.tcc.rag.testsupport.WhitespaceTokenizerDouble;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Fluxo completo de ingestão da tarefa 04 contra PostgreSQL real (Testcontainers) e
 * MockMvc: Tika, chunking, transações curtas e HTTP no mesmo processo.
 *
 * <p>Tokenizador: dublê determinístico de {@link LocalModels} via {@code @Primary},
 * porque os pesos do BGE-M3 não participam desta tarefa (o smoke real fica em
 * {@code LocalModelsSmokeIT}). Arquivos originais vão para {@code target/it-ingestion}.
 */
@Testcontainers
@SpringBootTest(properties = "rag.storage.directory=target/it-ingestion")
@AutoConfigureMockMvc
@Transactional
class DocumentIngestionIT {

    private static final String CORPUS = "astronomia";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.6-pg17").asCompatibleSubstituteFor("postgres"));

    @Autowired
    MockMvc mockMvc;

    @Autowired
    DocumentRepository documents;

    @Autowired
    DocumentChunkRepository chunks;

    @TestConfiguration(proxyBeanMethods = false)
    static class DeterministicTokenizer {
        @Bean
        @Primary
        LocalModels localModelsDouble() {
            return new WhitespaceTokenizerDouble();
        }
    }

    @Test
    void ingestsTwoPagePdfWithRealPageBoundariesAndStoresOriginal() throws Exception {
        byte[] pdf = TestPdfs.of(
                "Pagina um: o Sol e a estrela do Sistema Solar.",
                "Pagina dois: a Terra e o terceiro planeta do Sistema Solar.");

        String body = mockMvc.perform(upload("duas-paginas.pdf", "application/pdf", pdf, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.corpusId").value(CORPUS))
                .andExpect(jsonPath("$.filename").value("duas-paginas.pdf"))
                .andExpect(jsonPath("$.status").value("EXTRACTED"))
                .andExpect(jsonPath("$.chunkCount").value(2))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        Document stored = documents.findById(id).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(DocumentStatus.EXTRACTED);
        assertThat(stored.getErrorMessage()).isNull();
        assertThat(stored.getMediaType()).isEqualTo("application/pdf");
        assertThat(stored.getSha256()).isEqualTo(sha256(pdf));

        Path original = Path.of(stored.getStoragePath());
        assertThat(original.getFileName().toString()).isEqualTo(id + ".pdf");
        assertThat(Files.readAllBytes(original)).isEqualTo(pdf);
        assertThat(Files.exists(Path.of(stored.getStoragePath() + ".part"))).isFalse();

        String body2 = mockMvc.perform(get("/api/documents/{id}/chunks", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].ordinal").value(0))
                .andExpect(jsonPath("$[0].pageStart").value(1))
                .andExpect(jsonPath("$[0].pageEnd").value(1))
                .andExpect(jsonPath("$[0].section").doesNotExist())
                .andExpect(jsonPath("$[1].ordinal").value(1))
                .andExpect(jsonPath("$[1].pageStart").value(2))
                .andExpect(jsonPath("$[1].pageEnd").value(2))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        List<String> texts = JsonPath.read(body2, "$[*].text");
        assertThat(texts.get(0)).contains("o Sol e a estrela").doesNotContain("Pagina dois");
        assertThat(texts.get(1)).contains("a Terra e o terceiro planeta").doesNotContain("Pagina um");
    }

    @Test
    void ingestsPortugueseHtmlSplitBySectionsWithoutInventedPages() throws Exception {
        byte[] html = """
                <!DOCTYPE html>
                <html lang="pt-BR">
                <head>
                  <meta charset="utf-8">
                  <title>Não é texto do documento</title>
                </head>
                <body>
                  <h1>Alimentação</h1>
                  <p>Uma alimentação variada inclui frutas e verduras. O Guia recomenda água.</p>
                  <h2>Recomendações</h2>
                  <ul>
                    <li>Preferir alimentos in natura.</li>
                    <li>Limitar ultraprocessados.</li>
                  </ul>
                </body>
                </html>
                """.getBytes(StandardCharsets.UTF_8);

        String body = mockMvc.perform(upload("guia.html", "text/html", html, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filename").value("guia.html"))
                .andExpect(jsonPath("$.status").value("EXTRACTED"))
                .andExpect(jsonPath("$.chunkCount").value(2))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        assertThat(documents.findById(id).orElseThrow().getMediaType()).isEqualTo("text/html");

        String chunksJson = mockMvc.perform(get("/api/documents/{id}/chunks", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].section").value("Alimentação"))
                .andExpect(jsonPath("$[0].pageStart").doesNotExist())
                .andExpect(jsonPath("$[0].pageEnd").doesNotExist())
                .andExpect(jsonPath("$[1].section").value("Recomendações"))
                .andExpect(jsonPath("$[1].pageStart").doesNotExist())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        List<String> texts = JsonPath.read(chunksJson, "$[*].text");
        assertThat(texts.get(0))
                .contains("Alimentação", "frutas e verduras")
                .doesNotContain("Não é texto do documento", "<p>");
        assertThat(texts.get(1)).contains("Preferir alimentos in natura.", "Limitar ultraprocessados.");
    }

    @Test
    void duplicateUploadReturns200WithSameDocumentAndNoExtraChunks() throws Exception {
        byte[] content = """
                <html><body><p>Conteúdo idêntico enviado duas vezes no mesmo corpus.</p></body></html>
                """.getBytes(StandardCharsets.UTF_8);

        String first = mockMvc.perform(upload("original.html", "text/html", content, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("EXTRACTED"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = JsonPath.read(first, "$.id");
        Number chunkCount = JsonPath.read(first, "$.chunkCount");

        String second = mockMvc.perform(upload("copia.html", "text/html", content, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.filename").value("original.html"))
                .andExpect(jsonPath("$.status").value("EXTRACTED"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(JsonPath.<Number>read(second, "$.chunkCount")).isEqualTo(chunkCount);
        assertThat(documents.findByCorpusIdOrderByCreatedAtAscIdAsc(CORPUS)).hasSize(1);
        assertThat(chunks.countByDocumentId(UUID.fromString(id))).isEqualTo(chunkCount.longValue());
    }

    @Test
    void rejectsPlainTextWith415AndCreatesNoDocument() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "notas.txt", "text/plain",
                "texto simples, sem PDF nem HTML".getBytes(StandardCharsets.UTF_8));

        MvcResult rejected = mockMvc.perform(multipart("/api/corpora/{corpusId}/documents", CORPUS)
                        .file(file))
                .andExpect(status().isUnsupportedMediaType())
                .andReturn();

        String detail = JsonPath.read(
                rejected.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.detail");
        assertThat(detail).contains("Formato não aceito");
        assertThat(documents.findByCorpusIdOrderByCreatedAtAscIdAsc(CORPUS)).isEmpty();
    }

    @Test
    void blankPdfFailsExplicitlyWithFailedStatusAndNoChunks() throws Exception {
        byte[] pdf = TestPdfs.of("");

        String body = mockMvc.perform(upload("vazio.pdf", "application/pdf", pdf, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.chunkCount").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        String error = JsonPath.read(body, "$.errorMessage");
        assertThat(error).contains("Extração vazia");

        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        Document stored = documents.findById(id).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(stored.getErrorMessage()).contains("Extração vazia");
        // o original é preservado para auditoria, mesmo com falha
        assertThat(Files.exists(Path.of(stored.getStoragePath()))).isTrue();

        mockMvc.perform(get("/api/documents/{id}/chunks", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void longHtmlSplitsIntoOverlappingWindowsWithinTokenLimit() throws Exception {
        byte[] html = longHtml().getBytes(StandardCharsets.UTF_8);

        String body = mockMvc.perform(upload("longo.html", "text/html", html, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("EXTRACTED"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        long chunkCount = ((Number) JsonPath.read(body, "$.chunkCount")).longValue();
        assertThat(chunkCount).isGreaterThanOrEqualTo(3);

        String chunksJson = mockMvc.perform(get("/api/documents/{id}/chunks",
                        UUID.fromString(JsonPath.read(body, "$.id"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        List<String> texts = JsonPath.read(chunksJson, "$[*].text");
        List<Integer> tokenCounts = JsonPath.read(chunksJson, "$[*].tokenCount");
        List<Integer> ordinals = JsonPath.read(chunksJson, "$[*].ordinal");
        List<String> sections = JsonPath.read(chunksJson, "$[*].section");

        assertThat(texts).hasSize((int) chunkCount);
        assertThat(ordinals).containsExactlyElementsOf(
                IntStream.range(0, texts.size()).boxed().toList());
        assertThat(tokenCounts).allSatisfy(tokenCount -> {
            assertThat(tokenCount).isPositive();
            assertThat(tokenCount).as("janela de no máximo 350 tokens").isLessThanOrEqualTo(350);
        });
        assertThat(sections).containsOnly("Astronomia acessível");
        // nenhuma página é inventada para HTML
        assertThat(chunksJson).doesNotContainPattern("\"pageStart\"\\s*:\\s*\\d");
        assertThat(chunksJson).doesNotContainPattern("\"pageEnd\"\\s*:\\s*\\d");
        assertThat(texts).doesNotHaveDuplicates();
        assertThat(texts.get(0))
                .contains("Astronomia acessível", "Parágrafo 0 frase 0")
                .doesNotContain("Não é texto do documento");

        for (int index = 0; index + 1 < texts.size(); index++) {
            String[] current = words(texts.get(index));
            String[] next = words(texts.get(index + 1));
            assertThat(current.length).isGreaterThanOrEqualTo(50);
            assertThat(next.length).isGreaterThanOrEqualTo(50);
            assertThat(Arrays.copyOfRange(next, 0, 50))
                    .as("overlap de 50 tokens entre janelas do mesmo segmento")
                    .isEqualTo(Arrays.copyOfRange(current, current.length - 50, current.length));
        }
        String[] finalWords = words(texts.getLast());
        assertThat(finalWords[finalWords.length - 1]).isEqualTo("digital.");
    }

    @Test
    void persistsSourceUrlAndLicenseAndListsDocumentByCorpus() throws Exception {
        byte[] html = "<html><body><p>Metadados de origem do documento.</p></body></html>"
                .getBytes(StandardCharsets.UTF_8);

        String body = mockMvc.perform(upload("com-metadata.html", "text/html", html,
                        "https://exemplo.org/artigo", "CC-BY-4.0"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("EXTRACTED"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        Document stored = documents.findById(id).orElseThrow();
        assertThat(stored.getSourceUrl()).isEqualTo("https://exemplo.org/artigo");
        assertThat(stored.getLicense()).isEqualTo("CC-BY-4.0");

        mockMvc.perform(get("/api/corpora/{corpusId}/documents", CORPUS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].filename").value("com-metadata.html"))
                .andExpect(jsonPath("$[0].status").value("EXTRACTED"))
                .andExpect(jsonPath("$[0].chunkCount").value(1));
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(
            String filename, String contentType, byte[] content, String sourceUrl, String license) {
        MockMultipartFile file = new MockMultipartFile("file", filename, contentType, content);
        var builder = multipart("/api/corpora/{corpusId}/documents", CORPUS).file(file);
        if (sourceUrl != null) {
            builder.param("sourceUrl", sourceUrl);
        }
        if (license != null) {
            builder.param("license", license);
        }
        return builder;
    }

    /** Texto longo sem seção nova: força várias janelas dentro do mesmo segmento. */
    private static String longHtml() {
        StringBuilder html = new StringBuilder("""
                <!DOCTYPE html>
                <html lang="pt-BR">
                <head><meta charset="utf-8"><title>Não é texto do documento</title></head>
                <body><h1>Astronomia acessível</h1>
                """);
        for (int paragraph = 0; paragraph < 40; paragraph++) {
            html.append("<p>");
            for (int sentence = 0; sentence < 6; sentence++) {
                html.append("Parágrafo ").append(paragraph).append(" frase ").append(sentence)
                        .append(" fala sobre o Sistema Solar e a acessibilidade digital.");
            }
            html.append("</p>");
        }
        return html.append("</body></html>").toString();
    }

    private static String[] words(String text) {
        return text.trim().split("\\s+");
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }
}
