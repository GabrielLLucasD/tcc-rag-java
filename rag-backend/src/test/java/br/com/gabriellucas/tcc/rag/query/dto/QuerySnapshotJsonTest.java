package br.com.gabriellucas.tcc.rag.query.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

/**
 * Serialização Jackson do snapshot versionado — o mesmo caminho usado pelo Hibernate ao
 * mapear {@code rag_query.snapshot_json} (JsonJavaType + JacksonJsonFormatMapper).
 */
public class QuerySnapshotJsonTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void roundTripsVersionOneSnapshot() throws Exception {
        QuerySnapshot original = snapshot();

        String json = mapper.writeValueAsString(original);
        QuerySnapshot copy = mapper.readValue(json, QuerySnapshot.class);

        assertThat(copy).isEqualTo(original);
        assertThat(copy.version()).isEqualTo(QuerySnapshot.CURRENT_VERSION);
        assertThat(copy.candidates()).hasSize(2);
        assertThat(copy.sentChunks().get(0).text()).isEqualTo("trecho enviado 1");
        assertThat(copy.sentChunks().get(1).rank()).isEqualTo(2);
        assertThat(copy.prompt()).isEqualTo(original.prompt());
        assertThat(copy.timings().totalMs()).isEqualTo(1470L);
        assertThat(copy.usage().inputTokens()).isEqualTo(1050);
        assertThat(copy.parameters().temperature()).isEqualTo(0.3);
        assertThat(copy.parameters().thinking()).isTrue();
        assertThat(copy.parameters().contextWindow()).isEqualTo(16384);
        assertThat(copy.parameters().maxOutputTokens()).isEqualTo(768);
        assertThat(copy.parameters().rrfRankConstant()).isEqualTo(30);
        assertThat(json).contains("\"version\":1", "\"sentChunks\"", "\"modelDigest\"");
    }

    @Test
    void readsOlderParametersWithoutInventingMissingValues() throws Exception {
        SnapshotParameters parameters = mapper.readValue("""
                {"strategy":"HYBRID","vectorCandidates":20,"bm25Candidates":20,
                 "rerankCandidates":20,"selectedChunks":5,"maxContextTokens":4000}
                """, SnapshotParameters.class);
        assertThat(parameters.temperature()).isNull();
        assertThat(parameters.thinking()).isNull();
        assertThat(parameters.contextWindow()).isNull();
        assertThat(parameters.maxOutputTokens()).isNull();
        assertThat(parameters.rrfRankConstant()).isNull();
    }

    @Test
    void emptySnapshotIsValidJson() throws Exception {
        QuerySnapshot empty = QuerySnapshot.empty();

        String json = mapper.writeValueAsString(empty);
        QuerySnapshot copy = mapper.readValue(json, QuerySnapshot.class);

        assertThat(copy.version()).isEqualTo(QuerySnapshot.CURRENT_VERSION);
        assertThat(copy.candidates()).isEmpty();
        assertThat(copy.sentChunks()).isEmpty();
    }

    @Test
    void normalizesNullLists() {
        QuerySnapshot snapshot = new QuerySnapshot(QuerySnapshot.CURRENT_VERSION,
                null, null, null, null, null, null, null, null, null);
        assertThat(snapshot.candidates()).isEmpty();
        assertThat(snapshot.sentChunks()).isEmpty();
    }

    public static QuerySnapshot snapshot() {
        return new QuerySnapshot(QuerySnapshot.CURRENT_VERSION,
                List.of(
                        new SnapshotChunk(UUID.randomUUID(), UUID.randomUUID(),
                                "texto candidato 1", "capa.pdf", 1, 3, "introducao", 0.912, 1),
                        new SnapshotChunk(UUID.randomUUID(), UUID.randomUUID(),
                                "texto candidato 2", "capa.pdf", 4, 5, "introducao", 0.821, 2)),
                List.of(
                        new SnapshotChunk(UUID.randomUUID(), UUID.randomUUID(),
                                "trecho enviado 1", "capa.pdf", 1, 3, "introducao", 0.912, 1),
                        new SnapshotChunk(UUID.randomUUID(), UUID.randomUUID(),
                                "trecho enviado 2", "capa.pdf", 4, 5, "introducao", 0.821, 2)),
                "prompt completo da consulta",
                "qwen3:8b", "sha256:digest-do-modelo",
                new SnapshotParameters("HYBRID", 20, 20, 20, 5, 4000,
                        0.3, true, 16384, 768, 30),
                new SnapshotTimings(12L, 8L, 1450L, 1470L),
                new SnapshotUsage(1050, 42),
                "saída bruta do gerador");
    }
}
