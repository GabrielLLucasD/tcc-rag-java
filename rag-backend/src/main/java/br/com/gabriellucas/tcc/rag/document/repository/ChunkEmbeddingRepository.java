package br.com.gabriellucas.tcc.rag.document.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.config.RagProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Persistência SQL de {@code chunk_embedding} (pgvector) via JdbcTemplate.
 * <p>
 * O vetor é um {@code float[]} de dimensão fixa ({@code vector(1024)} por contrato; a dimensão
 * configurada em {@code rag.embedding.dimension} é validada antes de gravar) e é enviado como
 * literal parametrizado com cast explícito {@code ::vector}. O mapeamento JPA de {@code vector}
 * é evitado de propósito: a coluna vive apenas aqui e no SQL de busca vetorial (tarefa 05).
 */
@Repository
public class ChunkEmbeddingRepository {

    public record VectorSearchRow(UUID chunkId, UUID documentId, String text, String sourceName,
                                  Integer pageStart, Integer pageEnd, String section, double distance) {}

    /** Linha lida do banco para verificação e futuras operações de reindexação/busca. */
    public record ChunkEmbeddingRow(
            UUID chunkId,
            float[] embedding,
            String model,
            String modelRevision,
            Instant createdAt) {
    }

    private static final String UPSERT_SQL = """
            INSERT INTO chunk_embedding (chunk_id, embedding, model, model_revision, created_at)
            VALUES (?, ?::vector, ?, ?, ?)
            ON CONFLICT (chunk_id) DO UPDATE SET
                embedding = EXCLUDED.embedding,
                model = EXCLUDED.model,
                model_revision = EXCLUDED.model_revision,
                created_at = EXCLUDED.created_at
            """;

    private static final String SELECT_BY_DOCUMENT_SQL = """
            SELECT ce.chunk_id,
                   ce.embedding::text AS embedding,
                   ce.model,
                   ce.model_revision,
                   ce.created_at
            FROM chunk_embedding ce
            JOIN document_chunk dc ON dc.id = ce.chunk_id
            WHERE dc.document_id = ?
            ORDER BY dc.ordinal
            """;

    private static final String DELETE_BY_DOCUMENT_SQL = """
            DELETE FROM chunk_embedding ce
            USING document_chunk dc
            WHERE ce.chunk_id = dc.id AND dc.document_id = ?
            """;

    private static final String VECTOR_SEARCH_SQL = """
            SELECT ce.chunk_id, dc.document_id, dc.text, d.filename AS source_name,
                   dc.page_start, dc.page_end, dc.section,
                   ce.embedding <=> ?::vector AS distance
            FROM chunk_embedding ce
            JOIN document_chunk dc ON dc.id = ce.chunk_id
            JOIN document d ON d.id = dc.document_id
            WHERE d.corpus_id = ? AND d.status = 'READY'
            ORDER BY ce.embedding <=> ?::vector ASC, ce.chunk_id ASC
            LIMIT ?
            """;

    private final JdbcTemplate jdbc;
    private final RagProperties properties;

    public ChunkEmbeddingRepository(JdbcTemplate jdbc, RagProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    /** Grava (ou substitui, por chunk_id) o embedding de um trecho. */
    public void upsert(UUID chunkId, float[] embedding, String model, String modelRevision, Instant createdAt) {
        validateDimension(embedding);
        jdbc.update(UPSERT_SQL, chunkId, toVectorLiteral(embedding), model, modelRevision,
                Timestamp.from(createdAt));
    }

    /** Lê todos os embeddings de um documento, na ordem dos trechos. */
    public List<ChunkEmbeddingRow> findByDocumentId(UUID documentId) {
        return jdbc.query(SELECT_BY_DOCUMENT_SQL,
                (rs, rowNum) -> new ChunkEmbeddingRow(
                        rs.getObject("chunk_id", UUID.class),
                        parseVectorLiteral(rs.getString("embedding")),
                        rs.getString("model"),
                        rs.getString("model_revision"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()),
                documentId);
    }

    /** Remove todos os embeddings de um documento (usado na reindexação). */
    public void deleteByDocumentId(UUID documentId) {
        jdbc.update(DELETE_BY_DOCUMENT_SQL, documentId);
    }

    /** Busca somente trechos indexados de documentos READY de um corpus. */
    public List<VectorSearchRow> search(String corpusId, float[] queryEmbedding, int limit) {
        validateDimension(queryEmbedding);
        return jdbc.query(VECTOR_SEARCH_SQL,
                (rs, rowNum) -> new VectorSearchRow(
                        rs.getObject("chunk_id", UUID.class),
                        rs.getObject("document_id", UUID.class),
                        rs.getString("text"), rs.getString("source_name"),
                        (Integer) rs.getObject("page_start"), (Integer) rs.getObject("page_end"),
                        rs.getString("section"), rs.getDouble("distance")),
                toVectorLiteral(queryEmbedding), corpusId, toVectorLiteral(queryEmbedding), limit);
    }

    private void validateDimension(float[] embedding) {
        int expected = properties.embedding().dimension();
        if (embedding == null || embedding.length != expected) {
            throw new IllegalArgumentException(
                    "Embedding deve ter " + expected + " números (dimensão de vector(" + expected
                            + ")); recebido: " + (embedding == null ? "nulo" : embedding.length));
        }
        for (float value : embedding) {
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("Embedding contém valor não finito: " + value);
            }
        }
    }

    /** Formata "[v1,v2,...]" com precisão exata de round-trip de float. */
    static String toVectorLiteral(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 12 + 2);
        sb.append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(Float.toString(vector[i]));
        }
        return sb.append(']').toString();
    }

    /** Converte "[v1,v2,...]" (saída de {@code vector::text}) de volta em float[]. */
    static float[] parseVectorLiteral(String literal) {
        String inner = literal.substring(1, literal.length() - 1);
        if (inner.isBlank()) {
            return new float[0];
        }
        String[] parts = inner.split(",");
        float[] out = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = Float.parseFloat(parts[i].trim());
        }
        return out;
    }
}
