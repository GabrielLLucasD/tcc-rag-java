package br.com.gabriellucas.tcc.rag.localmodel;

import java.util.List;
import java.util.UUID;

/** Fronteira local usada pela ingestão, composição de contexto e recuperação. */
public interface LocalModels {
    enum Tokenizer { EMBEDDING, GENERATION }
    record Candidate(UUID chunkId, String text) { }
    record ScoredCandidate(UUID chunkId, double score) { }
    record RerankResult(List<ScoredCandidate> results, String model, String revision) {
        public RerankResult { results = List.copyOf(results); }
    }
    long[] encode(String text, Tokenizer tokenizer);
    String decode(long[] tokens, Tokenizer tokenizer);
    RerankResult rerank(String question, List<Candidate> candidates);
}
