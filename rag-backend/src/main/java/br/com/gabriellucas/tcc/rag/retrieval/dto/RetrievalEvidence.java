package br.com.gabriellucas.tcc.rag.retrieval.dto;

import java.util.UUID;

/** Evidência dos rankings intermediários para auditoria do experimento. */
public record RetrievalEvidence(UUID chunkId, Integer vectorRank, Integer bm25Rank,
                                double rrfScore, Double rerankScore) { }
