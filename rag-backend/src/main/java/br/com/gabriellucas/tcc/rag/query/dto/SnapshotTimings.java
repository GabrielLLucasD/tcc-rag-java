package br.com.gabriellucas.tcc.rag.query.dto;

/** Tempos medidos com relógio monotônico, registrados no snapshot. Nulos quando a etapa não rodou. */
public record SnapshotTimings(
        Long retrievalMs,
        Long rerankMs,
        Long generationMs,
        Long totalMs) {
}