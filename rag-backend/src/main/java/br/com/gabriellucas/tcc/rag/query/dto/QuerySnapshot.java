package br.com.gabriellucas.tcc.rag.query.dto;

import java.util.List;

/**
 * Snapshot versionado persistido em {@code rag_query.snapshot_json}. A versão permite
 * interpretar campos quando o formato evoluir; candidatos e trechos enviados guardam o
 * texto completo e a ordem, além de prompt, modelo/digest, parâmetros, tempos, uso e
 * saída bruta quando disponíveis.
 */
public record QuerySnapshot(
        int version,
        List<SnapshotChunk> candidates,
        List<SnapshotChunk> sentChunks,
        String prompt,
        String model,
        String modelDigest,
        SnapshotParameters parameters,
        SnapshotTimings timings,
        SnapshotUsage usage,
        String rawOutput) {

    public static final int CURRENT_VERSION = 1;

    public QuerySnapshot {
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
        sentChunks = sentChunks == null ? List.of() : List.copyOf(sentChunks);
    }

    /** Snapshot vazio usado ao criar a consulta, antes de qualquer etapa executar. */
    public static QuerySnapshot empty() {
        return new QuerySnapshot(CURRENT_VERSION, List.of(), List.of(),
                null, null, null, null, null, null, null);
    }
}