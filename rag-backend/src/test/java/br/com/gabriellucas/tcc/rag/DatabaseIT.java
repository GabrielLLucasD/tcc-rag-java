package br.com.gabriellucas.tcc.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.corpus.repository.CorpusRepository;
import br.com.gabriellucas.tcc.rag.document.entity.Document;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentChunk;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentStatus;
import br.com.gabriellucas.tcc.rag.document.repository.ChunkEmbeddingRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentChunkRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.document.service.DocumentStateService;
import br.com.gabriellucas.tcc.rag.query.dto.QuerySnapshot;
import br.com.gabriellucas.tcc.rag.query.entity.QueryStatus;
import br.com.gabriellucas.tcc.rag.query.entity.RagQuery;
import br.com.gabriellucas.tcc.rag.query.dto.QuerySnapshotJsonTest;
import br.com.gabriellucas.tcc.rag.query.repository.RagQueryRepository;
import br.com.gabriellucas.tcc.rag.query.service.QueryStateService;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
import br.com.gabriellucas.tcc.rag.shared.error.ConflictException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Executado com -Pintegration; usa PostgreSQL/pgvector reais em Docker. */
@Testcontainers
@SpringBootTest
class DatabaseIT {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.6-pg17").asCompatibleSubstituteFor("postgres"));

    @Autowired
    CorpusRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DocumentRepository documents;

    @Autowired
    DocumentChunkRepository chunks;

    @Autowired
    RagQueryRepository queries;

    @Autowired
    ChunkEmbeddingRepository embeddings;

    @Autowired
    DocumentStateService documentState;

    @Autowired
    QueryStateService queryState;

    @Autowired
    br.com.gabriellucas.tcc.rag.evaluation.EvaluationStore evaluations;

    @Test
    void detachedChunksRetainSourceMetadataForLuceneIndexing() {
        Document document = newDocument(corpus("astronomia"), "detached-source.pdf");
        documents.saveAndFlush(document);
        chunks.saveAndFlush(new DocumentChunk(UUID.randomUUID(), document, 0,
                "Texto para indexação", "e".repeat(64), 8, 1, 1, null));
        // O método de repositório encerra sua transação antes deste acesso.
        var detached = chunks.findByDocumentIdOrderByOrdinalAsc(document.getId());
        assertThat(detached.getFirst().getDocument().getFilename()).isEqualTo("detached-source.pdf");
    }

    @Test
    void evaluationAttemptsPreserveSnapshotsAndNeverTurnFailureIntoZero() {
        var q = new RagQuery(UUID.randomUUID(), corpus("astronomia"), "Pergunta de teste",
                RetrievalStrategy.BM25, Instant.now());
        queries.saveAndFlush(q);
        UUID first=UUID.randomUUID(), second=UUID.randomUUID();
        evaluations.start(first,q.getId(),java.util.Map.of("protocol","test","question","órbita"));
        evaluations.finish(first,"SUCCEEDED",0.5,null,java.util.Map.of("claims",List.of("órbita")));
        evaluations.start(second,q.getId(),java.util.Map.of("protocol","test"));
        evaluations.finish(second,"FAILED",null,"offline",java.util.Map.of("rawResponse","incompleto"));
        assertThat(evaluations.get(first).get("score")).isEqualTo(0.5);
        assertThat(evaluations.get(second).get("score")).isNull();
        assertThat(evaluations.get(second).get("error")).isEqualTo("offline");
        assertThat(evaluations.ids(q.getId())).containsExactly(first,second);
        assertThat(evaluations.get(first).get("snapshot").toString()).contains("órbita");
    }

    @Test
    void migratesSchemaAndEnablesVectorQueries() {
        assertThat(repository.findAll()).extracting("id")
                .containsExactlyInAnyOrder("astronomia", "alimentacao", "acessibilidade");
        assertThat(jdbc.queryForObject(
                "SELECT '[1,0]'::vector <=> '[1,0]'::vector", Double.class)).isZero();
    }

    @Test
    void listsCorporaOrderedById() {
        assertThat(repository.findAll(Sort.by(Sort.Direction.ASC, "id"))).extracting("id")
                .containsExactly("acessibilidade", "alimentacao", "astronomia");
    }

    @Test
    void migratesV2Tables() {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_name IN ('document', 'document_chunk', 'chunk_embedding', 'rag_query')
                """, String.class);
        assertThat(tables).containsExactlyInAnyOrder(
                "document", "document_chunk", "chunk_embedding", "rag_query");
    }

    @Test
    void persistsRagQueryWithJsonBSnapshotAndAuditFields() {
        Corpus astronomy = corpus("astronomia");
        UUID queryId = UUID.randomUUID();
        QuerySnapshot snapshot = QuerySnapshotJsonTest.snapshot();
        RagQuery query = new RagQuery(queryId, astronomy,
                "O que é um buraco negro?", RetrievalStrategy.HYBRID,
                Instant.parse("2026-10-11T12:00:00Z"));
        query.updateSnapshot(snapshot);

        queries.saveAndFlush(query);

        RagQuery loaded = queries.findById(queryId).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(QueryStatus.RUNNING);
        assertThat(loaded.getQuestion()).isEqualTo("O que é um buraco negro?");
        assertThat(loaded.getStrategy()).isEqualTo(RetrievalStrategy.HYBRID);
        assertThat(loaded.getSnapshot()).isEqualTo(snapshot);
        assertThat(loaded.getSnapshot().sentChunks().get(0).text()).isEqualTo("trecho enviado 1");
        assertThat(loaded.getAnswer()).isNull();
        assertThat(loaded.getFinishedAt()).isNull();

        // snapshot_json é JSONB de verdade: operadores jsonb funcionam no PostgreSQL.
        assertThat(jdbc.queryForObject(
                "SELECT snapshot_json ->> 'version' FROM rag_query WHERE id = ?",
                String.class, queryId)).isEqualTo("1");
        assertThat(jdbc.queryForObject(
                "SELECT jsonb_array_length(snapshot_json -> 'sentChunks') FROM rag_query WHERE id = ?",
                Integer.class, queryId)).isEqualTo(2);
    }

    @Test
    void documentStateServicePersistsTransitions() {
        Document document = newDocument(corpus("astronomia"), "artigo-novo.pdf");
        documents.saveAndFlush(document);
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.PROCESSING);

        documentState.markExtracted(document.getId());
        documentState.beginIndexing(document.getId());
        Document ready = documentState.markReady(document.getId());
        assertThat(ready.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(documents.findById(document.getId()).orElseThrow().getStatus())
                .isEqualTo(DocumentStatus.READY);
    }

    @Test
    void retriesFailedIndexingWithoutReplacingChunks() {
        Document document = newDocument(corpus("astronomia"), "retry.pdf");
        documents.saveAndFlush(document);
        DocumentChunk chunk = new DocumentChunk(UUID.randomUUID(), document, 0,
                "trecho preservado", "d".repeat(64), 5, 1, 1, null);
        chunks.saveAndFlush(chunk);
        documentState.markExtracted(document.getId());
        documentState.beginIndexing(document.getId());
        documentState.markFailed(document.getId(), "Ollama indisponível");

        documentState.beginIndexing(document.getId());

        Document loaded = documents.findById(document.getId()).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(DocumentStatus.INDEXING);
        assertThat(loaded.getErrorMessage()).isNull();
        assertThat(chunks.findByDocumentIdOrderByOrdinalAsc(document.getId()))
                .extracting(DocumentChunk::getId).containsExactly(chunk.getId());
        documentState.markReady(document.getId());
    }

    @Test
    void failedExtractionWithoutChunksCannotBeIndexed() {
        Document document = newDocument(corpus("astronomia"), "empty.pdf");
        documents.saveAndFlush(document);
        documentState.markFailed(document.getId(), "Extração vazia");

        assertThatThrownBy(() -> documentState.beginIndexing(document.getId()))
                .isInstanceOf(ConflictException.class);
        Document loaded = documents.findById(document.getId()).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(loaded.getErrorMessage()).isEqualTo("Extração vazia");
    }

    @Test
    void queryStateServicePersistsSuccessAndFailure() {
        Corpus astronomy = corpus("astronomia");

        RagQuery succeeded = new RagQuery(UUID.randomUUID(), astronomy, "Pergunta vencedora?",
                RetrievalStrategy.VECTOR, Instant.now());
        queryState.start(succeeded);
        RagQuery completed = queryState.succeed(succeeded.getId(), "resposta final", false,
                "qwen3:8b", QuerySnapshot.empty());
        assertThat(completed.getStatus()).isEqualTo(QueryStatus.SUCCEEDED);
        assertThat(completed.getFinishedAt()).isNotNull();

        RagQuery failed = new RagQuery(UUID.randomUUID(), astronomy, "Pergunta sem modelo?",
                RetrievalStrategy.BM25, Instant.now());
        queryState.start(failed);
        RagQuery broken = queryState.fail(failed.getId(), "modelo indisponível");
        assertThat(broken.getStatus()).isEqualTo(QueryStatus.FAILED);
        assertThat(broken.getErrorMessage()).isEqualTo("modelo indisponível");
    }

    @Test
    void rejectsDuplicateCorpusAndSha256() {
        Corpus corpus = corpus("alimentacao");
        String sha256 = "a".repeat(64);
        documents.saveAndFlush(newDocument(corpus, "guia.pdf", sha256));

        Document duplicate = newDocument(corpus, "guia-copia.pdf", sha256);
        assertThatThrownBy(() -> documents.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsChunkPointingToUnknownDocument() {
        Corpus corpus = corpus("acessibilidade");
        Document ghost = newDocument(corpus, "ghost.pdf");
        DocumentChunk chunk = new DocumentChunk(UUID.randomUUID(), ghost, 0,
                "texto", "b".repeat(64), 10, 1, 2, "secao");
        assertThatThrownBy(() -> chunks.saveAndFlush(chunk))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void persistsReadsAndDeletesEmbeddingsForDocument() {
        Document document = newDocument(corpus("astronomia"), "embedding.pdf");
        documents.saveAndFlush(document);
        DocumentChunk chunk = new DocumentChunk(UUID.randomUUID(), document, 0,
                "texto do trecho", "c".repeat(64), 42, 1, 2, "introducao");
        chunks.saveAndFlush(chunk);

        float[] embedding = new float[1024];
        embedding[0] = 0.5f;
        embedding[1] = -0.25f;
        embedding[1023] = 1.0f;
        Instant createdAt = Instant.parse("2026-10-11T12:00:00Z");
        embeddings.upsert(chunk.getId(), embedding, "bge-m3", "rev-1", createdAt);

        List<ChunkEmbeddingRepository.ChunkEmbeddingRow> rows =
                embeddings.findByDocumentId(document.getId());
        assertThat(rows).hasSize(1);
        ChunkEmbeddingRepository.ChunkEmbeddingRow row = rows.get(0);
        assertThat(row.chunkId()).isEqualTo(chunk.getId());
        assertThat(row.embedding()).containsExactly(embedding);
        assertThat(row.model()).isEqualTo("bge-m3");
        assertThat(row.modelRevision()).isEqualTo("rev-1");
        assertThat(row.createdAt()).isEqualTo(createdAt);

        // upsert substitui por chunk_id sem criar linha nova
        float[] replacement = new float[1024];
        replacement[0] = 0.9f;
        embeddings.upsert(chunk.getId(), replacement, "bge-m3", "rev-2", createdAt.plusSeconds(60));
        rows = embeddings.findByDocumentId(document.getId());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).embedding()[0]).isEqualTo(0.9f);
        assertThat(rows.get(0).modelRevision()).isEqualTo("rev-2");

        // reindexação: remoção por documento e estado final vazio
        embeddings.deleteByDocumentId(document.getId());
        assertThat(embeddings.findByDocumentId(document.getId())).isEmpty();
    }

    private Corpus corpus(String id) {
        return repository.findById(id).orElseThrow();
    }

    private static Document newDocument(Corpus corpus, String filename) {
        return newDocument(corpus, filename, UUID.randomUUID().toString().replace("-", ""));
    }

    private static Document newDocument(Corpus corpus, String filename, String sha256) {
        return new Document(UUID.randomUUID(), corpus, filename, "application/pdf", null,
                null, sha256, "data/" + UUID.randomUUID(), Instant.now());
    }
}
