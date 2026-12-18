package br.com.gabriellucas.tcc.rag.document.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;

import br.com.gabriellucas.tcc.rag.document.service.TextChunker.Segment;
import br.com.gabriellucas.tcc.rag.testsupport.TestPdfs;
import org.apache.tika.mime.MediaType;
import org.junit.jupiter.api.Test;

class DocumentTextExtractorTest {

    private final DocumentTextExtractor extractor = new DocumentTextExtractor();

    @Test
    void extractsRealPageBoundariesFromTwoPagePdf() throws Exception {
        byte[] pdf = TestPdfs.of(
                "Pagina um: o Sol e a estrela do Sistema Solar.",
                "Pagina dois: a Terra e o terceiro planeta do Sistema Solar.");

        List<Segment> segments = extractor.extract(pdf, MediaType.application("pdf"), "duas-paginas.pdf");

        assertThat(segments).hasSize(2);
        assertThat(segments).extracting(Segment::page).containsExactly(1, 2);
        assertThat(segments.get(0).text()).contains("o Sol e a estrela")
                .doesNotContain("Pagina dois");
        assertThat(segments.get(1).text()).contains("a Terra e o terceiro planeta")
                .doesNotContain("Pagina um");
        assertThat(segments).allSatisfy(segment -> assertThat(segment.section()).isNull());
    }

    @Test
    void keepsEmptyPageNumberingWithoutCreatingEmptySegment() throws Exception {
        byte[] pdf = TestPdfs.of("", "Página depois de uma página sem texto.");

        List<Segment> segments = extractor.extract(pdf, MediaType.application("pdf"), "em-branco.pdf");

        assertThat(segments).hasSize(1);
        assertThat(segments.getFirst().page()).isEqualTo(2)
                .as("a numeração acompanha as páginas reais, inclusive a vazia");
    }

    @Test
    void blankPdfYieldsNoSegmentSoIngestionFailsExplicitly() throws Exception {
        byte[] pdf = TestPdfs.of("");

        assertThat(extractor.extract(pdf, MediaType.application("pdf"), "vazio.pdf")).isEmpty();
    }

    @Test
    void extractsPortugueseHtmlWithHeadingsAsSectionsAndNoInventedPage() throws Exception {
        String html = """
                <!DOCTYPE html>
                <html lang="pt-BR">
                <head>
                  <meta charset="utf-8">
                  <title>Título da página que não é texto do documento</title>
                </head>
                <body>
                  <h1>Alimentação</h1>
                  <p>Uma alimentação variada inclui frutas e verduras. &nbsp;O Guia recomenda água.</p>
                  <h2>Recomendações</h2>
                  <ul>
                    <li>Preferir alimentos in natura.</li>
                    <li>Limitar ultraprocessados.</li>
                  </ul>
                </body>
                </html>
                """;

        List<Segment> segments = extractor.extract(
                html.getBytes(StandardCharsets.UTF_8), MediaType.text("html"), "guia.html");

        assertThat(segments).hasSize(2);
        assertThat(segments).allSatisfy(segment -> {
            assertThat(segment.page()).as("HTML não recebe página inventada").isNull();
        });
        assertThat(segments.get(0).section()).isEqualTo("Alimentação");
        assertThat(segments.get(0).text())
                .contains("Alimentação", "frutas e verduras")
                .doesNotContain("\u00A0", "Título da página", "<p>");
        assertThat(segments.get(1).section()).isEqualTo("Recomendações");
        assertThat(segments.get(1).text())
                .contains("Recomendações", "Preferir alimentos in natura.", "Limitar ultraprocessados.")
                .containsSubsequence("Preferir alimentos in natura.", "Limitar ultraprocessados.");
    }

    @Test
    void keepsTextOfHtmlWithoutHeadingsAsSingleSectionlessSegment() throws Exception {
        String html = """
                <html><body><p>Acessibilidade digital: o eMAG orienta o conteúdo de acessibilidade.</p>
                <p>Segundo parágrafo, com acentuação e pontuação.</p></body></html>
                """;

        List<Segment> segments = extractor.extract(
                html.getBytes(StandardCharsets.UTF_8), MediaType.text("html"), "emag.html");

        assertThat(segments).hasSize(1);
        assertThat(segments.getFirst().page()).isNull();
        assertThat(segments.getFirst().section()).isNull();
        assertThat(segments.getFirst().text())
                .contains("Acessibilidade digital", "Segundo parágrafo")
                .contains("\n\n")
                .doesNotContain("<p>");
    }

    @Test
    void preservesAccentsAndUnicodeFromHtmlAndPdf() throws Exception {
        byte[] pdf = TestPdfs.of("A ação climática afeta o coração das cidades brasileiras.");
        String html = "<html><body><p>A ação climática afeta o coração das cidades brasileiras.</p></body></html>";

        List<Segment> fromPdf = extractor.extract(pdf, MediaType.application("pdf"), "clima.pdf");
        List<Segment> fromHtml = extractor.extract(
                html.getBytes(StandardCharsets.UTF_8), MediaType.text("html"), "clima.html");

        assertThat(fromPdf.getFirst().text()).contains("ação", "coração", "brasileiras");
        assertThat(fromHtml.getFirst().text()).contains("ação", "coração", "brasileiras");
    }
}
