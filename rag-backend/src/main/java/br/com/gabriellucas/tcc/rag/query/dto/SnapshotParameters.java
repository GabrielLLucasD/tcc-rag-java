package br.com.gabriellucas.tcc.rag.query.dto;

/** Parâmetros de execução registrados no snapshot (estratégia e limites usados). */
public record SnapshotParameters(
        String strategy,
        Integer vectorCandidates,
        Integer bm25Candidates,
        Integer rerankCandidates,
        Integer selectedChunks,
        Integer maxContextTokens,
        Double temperature,
        Boolean thinking,
        Integer contextWindow,
        Integer maxOutputTokens,
        Integer rrfRankConstant) {
}
