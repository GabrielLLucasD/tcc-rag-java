package br.com.gabriellucas.tcc.rag.retrieval.bm25;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import java.nio.file.Files;
import java.util.UUID;
import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.document.entity.Document;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentChunk;
import br.com.gabriellucas.tcc.rag.testsupport.TestRagProperties;
import org.junit.jupiter.api.Test;

class LuceneIndexTest {
    @Test void searchesPortugueseTermsAndPublishesOnlyReadyDocuments() throws Exception {
        var dir = Files.createTempDirectory("bm25-");
        RagProperties base = TestRagProperties.chunking(350, 50);
        var p = new RagProperties(base.generation(), base.embedding(), new RagProperties.Storage(dir.toString()),
                base.localModels(), base.chunking(), base.retrieval());
        var index = new LuceneIndex(p);
        var corpus = mock(Corpus.class);
        var document = new Document(UUID.randomUUID(), corpus, "astronomia.pdf", "application/pdf", null, null, "a", "x", java.time.Instant.now());
        var chunk = new DocumentChunk(UUID.randomUUID(), document, 0, "A estrela Sol ilumina a Terra.", "b", 6, 1, 1, null);
        index.index("astronomia", java.util.List.of(chunk));
        assertThat(index.search("astronomia", "estrela terra", 20)).isEmpty();
        index.publish("astronomia", document.getId(), java.util.List.of(chunk));
        index.publish("astronomia", document.getId(), java.util.List.of(chunk));
        var results = index.search("astronomia", "estrela Terra", 20);
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().text()).contains("Sol");
        assertThat(index.search("astronomia", "e a de", 20)).isEmpty();
        assertThatThrownBy(() -> index.search("outro-corpus", "estrela", 20))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ausente");
    }
}
