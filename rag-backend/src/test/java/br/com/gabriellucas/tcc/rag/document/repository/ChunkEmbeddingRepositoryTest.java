package br.com.gabriellucas.tcc.rag.document.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.net.URI;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.config.RagProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

/** Validação de dimensão/finitos e formato do binding vetorial; sem banco. */
class ChunkEmbeddingRepositoryTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ChunkEmbeddingRepository repository = new ChunkEmbeddingRepository(jdbc, defaults());

    @Test
    void bindsVectorLiteralWithCastAndRestOfParameters() {
        float[] embedding = new float[1024];
        embedding[0] = 0.5f;
        embedding[1] = -0.25f;
        embedding[511] = 1e-4f;
        embedding[1023] = 1.0f;
        UUID chunkId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-10-11T12:00:00Z");

        repository.upsert(chunkId, embedding, "bge-m3", "rev-1", createdAt);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(sql.capture(), args.capture());

        assertThat(sql.getValue())
                .contains("VALUES (?, ?::vector, ?, ?, ?)")
                .contains("ON CONFLICT (chunk_id) DO UPDATE");
        Object[] bound = args.getValue();
        assertThat(bound).hasSize(5);
        assertThat(bound[0]).isEqualTo(chunkId);
        String literal = (String) bound[1];
        assertThat(literal).startsWith("[0.5,-0.25,").endsWith(",1.0]").contains("1.0E-4");
        assertThat(ChunkEmbeddingRepository.parseVectorLiteral(literal)).containsExactly(embedding);
        assertThat(bound[2]).isEqualTo("bge-m3");
        assertThat(bound[3]).isEqualTo("rev-1");
        assertThat(bound[4]).isEqualTo(Timestamp.from(createdAt));
    }

    @Test
    void rejectsWrongDimensionWithoutTouchingDatabase() {
        assertThatThrownBy(() -> repository.upsert(UUID.randomUUID(), new float[1023],
                "bge-m3", null, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dimensão");
        assertThatThrownBy(() -> repository.upsert(UUID.randomUUID(), new float[1025],
                "bge-m3", null, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repository.upsert(UUID.randomUUID(), null,
                "bge-m3", null, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsNonFiniteValues() {
        float[] embedding = new float[1024];
        embedding[42] = Float.NaN;
        assertThatThrownBy(() -> repository.upsert(UUID.randomUUID(), embedding,
                "bge-m3", null, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("não finito");

        float[] withInfinity = new float[1024];
        withInfinity[7] = Float.POSITIVE_INFINITY;
        assertThatThrownBy(() -> repository.upsert(UUID.randomUUID(), withInfinity,
                "bge-m3", null, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void vectorLiteralRoundTripsExactly() {
        float[] original = new float[] {0.012345678f, -3.5f, 1e-4f, 1.0f, -0.0f};
        assertThat(ChunkEmbeddingRepository.parseVectorLiteral(
                ChunkEmbeddingRepository.toVectorLiteral(original))).containsExactly(original);
        assertThat(ChunkEmbeddingRepository.parseVectorLiteral("[]")).isEmpty();
    }

    @Test
    void deleteByDocumentIdBindsDocument() {
        UUID documentId = UUID.randomUUID();
        repository.deleteByDocumentId(documentId);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(any(String.class), args.capture());
        assertThat(args.getValue()).containsExactly(documentId);
    }

    private static RagProperties defaults() {
        return new RagProperties(
                new RagProperties.Generation(false, URI.create("http://localhost:11434"),
                        "qwen3:8b", 0.0, false, 512, 8192, 4000, Duration.ofSeconds(300)),
                new RagProperties.Embedding(false, URI.create("http://localhost:11434"),
                        "bge-m3", 1024, Duration.ofSeconds(300)),
                new RagProperties.Storage("./data"),
                new RagProperties.LocalModels(false, "./data/models", 2),
                new RagProperties.Chunking(350, 50),
                new RagProperties.Retrieval(20, 20, 20, 5, 60));
    }
}
