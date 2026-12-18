package br.com.gabriellucas.tcc.rag.retrieval.dto;

import java.util.List;

import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;

/** Resultado da recuperação: candidatos totais e trechos selecionados, com tempos parciais. */
public record RetrievalResult(
        RetrievalStrategy strategy,
        List<RetrievedChunk> candidates,
        List<RetrievedChunk> selected,
        long retrievalMs,
        long rerankMs,
        List<RetrievalEvidence> evidence) {

    public RetrievalResult {
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
        selected = selected == null ? List.of() : List.copyOf(selected);
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }
}
