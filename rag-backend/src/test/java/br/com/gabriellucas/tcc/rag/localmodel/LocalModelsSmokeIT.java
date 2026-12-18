package br.com.gabriellucas.tcc.rag.localmodel;

import static org.assertj.core.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.document.service.TextChunker;
import br.com.gabriellucas.tcc.rag.document.service.TextNormalizer;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels.*;
import br.com.gabriellucas.tcc.rag.shared.error.InvalidRequestException;
import br.com.gabriellucas.tcc.rag.testsupport.TestRagProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

@EnabledIfSystemProperty(named = "localModelsSmoke", matches = "true")
class LocalModelsSmokeIT {
    @Test void tokenizesAndReranksPortugueseWithRealJavaModels() throws Exception {
        try (var models = new LocalModelService(new RagProperties.LocalModels(true, "./data/models", 2))) {
            String text = "A Terra orbita o Sol. A alimentação deve ser variada.";
            StringBuilder report = new StringBuilder("Execução Java real: " + java.time.Instant.now() + "\n");
            for (Tokenizer tokenizer : Tokenizer.values()) {
                long[] ids = models.encode(text, tokenizer);
                assertThat(ids).isNotEmpty();
                assertThat(models.decode(ids, tokenizer)).isEqualTo(text);
                report.append(tokenizer).append(" tokens=").append(ids.length).append('\n');
                assertThatThrownBy(() -> models.decode(new long[] {Integer.MAX_VALUE}, tokenizer))
                        .isInstanceOf(InvalidRequestException.class);
            }
            var candidates = List.of(
                    new Candidate(UUID.fromString("00000000-0000-0000-0000-000000000001"), "A Terra orbita o Sol, a estrela do Sistema Solar."),
                    new Candidate(UUID.fromString("00000000-0000-0000-0000-000000000002"), "Uma alimentação variada inclui frutas e verduras."));
            long start = System.nanoTime();
            var response = models.rerank("Qual estrela a Terra orbita?", candidates);
            assertThat(response.results()).hasSize(2);
            assertThat(response.results().getFirst().score()).isGreaterThan(response.results().getLast().score());
            report.append(response).append("\nTempo com carga inicial (ms)=").append((System.nanoTime() - start)/1_000_000).append('\n');
            assertThatThrownBy(() -> models.rerank("Qual estrela?", List.of(new Candidate(UUID.randomUUID(), "Terra ".repeat(2000)))))
                    .isInstanceOf(InvalidRequestException.class).hasMessageContaining("1024");
            Files.createDirectories(Path.of("target"));
            Files.writeString(Path.of("target/local-models-smoke.txt"), report);
            System.out.println(report);
        }
    }

    @Test
    void chunksPortugueseTextWithRealEmbeddingTokenizer() throws Exception {
        try (var models = new LocalModelService(new RagProperties.LocalModels(true, "./data/models", 2))) {
            TextChunker chunker = new TextChunker(models, TestRagProperties.chunking(350, 50));
            StringBuilder source = new StringBuilder();
            for (int i = 0; i < 40; i++) {
                source.append("A ingestão do documento número ").append(i)
                        .append(" separa o texto por página e por seção, preservando a acentuação")
                        .append(" portuguesa como coração, ação e não dentro de uma frase completa. ");
            }
            String normalized = TextNormalizer.normalize(source.toString());
            long start = System.nanoTime();
            int totalTokens = models.encode(normalized, Tokenizer.EMBEDDING).length;
            assertThat(totalTokens).isGreaterThan(350);

            var drafts = chunker.chunk(List.of(
                    new TextChunker.Segment(source.toString(), 7, "Introdução")));

            StringBuilder joined = new StringBuilder();
            assertThat(drafts.size()).isGreaterThanOrEqualTo(2);
            assertThat(drafts).allSatisfy(draft -> {
                assertThat(draft.tokenCount()).isLessThanOrEqualTo(350);
                assertThat(draft.tokenCount())
                        .isEqualTo(models.encode(draft.text(), Tokenizer.EMBEDDING).length);
                assertThat(draft.pageStart()).isEqualTo(7);
                assertThat(draft.pageEnd()).isEqualTo(7);
                assertThat(draft.section()).isEqualTo("Introdução");
            });
            for (TextChunker.ChunkDraft draft : drafts) {
                joined.append(draft.text()).append('\n');
            }
            // Início e fim do segmento permanecem íntegros nas extremidades dos trechos.
            assertThat(normalized).startsWith(drafts.getFirst().text());
            assertThat(normalized).endsWith(drafts.getLast().text());
            // A sobreposição de 50 tokens faz a soma exceder o total do segmento.
            int sum = drafts.stream().mapToInt(TextChunker.ChunkDraft::tokenCount).sum();
            assertThat(sum).isGreaterThan(totalTokens);
            // O miolo do texto também é coberto: a marca do meio do segmento aparece em algum trecho.
            assertThat(normalized).contains("documento número 20");
            assertThat(joined.toString()).contains("documento número 20");

            String report = "Chunking real (BGE-M3): segmento=" + totalTokens
                    + " tokens, trechos=" + drafts.size()
                    + ", soma dos tokenCount=" + sum
                    + ", maior tokenCount=" + drafts.stream()
                            .mapToInt(TextChunker.ChunkDraft::tokenCount).max().orElse(0)
                    + ", tempo da divisão (ms)=" + (System.nanoTime() - start) / 1_000_000 + "\n";
            Files.createDirectories(Path.of("target"));
            Files.writeString(Path.of("target/local-models-chunking-smoke.txt"), report);
            System.out.println(report);
        }
    }
}
