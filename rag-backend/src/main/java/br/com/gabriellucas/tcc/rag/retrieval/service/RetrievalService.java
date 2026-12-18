package br.com.gabriellucas.tcc.rag.retrieval.service;

import java.util.*;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;
import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentStatus;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
import br.com.gabriellucas.tcc.rag.retrieval.dto.*;
import br.com.gabriellucas.tcc.rag.shared.error.ConflictException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@ConditionalOnBean(dev.langchain4j.model.embedding.EmbeddingModel.class)
public class RetrievalService {
    private final VectorSearchService vector;
    private final Bm25SearchService bm25;
    private final LocalModels models;
    private final DocumentRepository documents;
    private final RagProperties properties;
    private final LongSupplier nanoTime;

    @Autowired
    public RetrievalService(VectorSearchService vector, Bm25SearchService bm25, LocalModels models,
            DocumentRepository documents, RagProperties properties) {
        this(vector, bm25, models, documents, properties, System::nanoTime);
    }

    RetrievalService(VectorSearchService vector, Bm25SearchService bm25, LocalModels models,
            DocumentRepository documents, RagProperties properties, LongSupplier nanoTime) {
        this.vector = vector; this.bm25 = bm25; this.models = models; this.documents = documents; this.properties = properties;
        this.nanoTime = nanoTime;
    }

    public RetrievalResult search(String corpusId, String question, RetrievalStrategy strategy) {
        if (corpusId == null || corpusId.isBlank() || question == null || question.isBlank() || strategy == null)
            throw new IllegalArgumentException("Corpus, pergunta e estratégia são obrigatórios");
        if (documents.countByCorpusIdAndStatus(corpusId, DocumentStatus.READY) == 0)
            throw new ConflictException("Corpus não possui documentos READY");
        long start = nanoTime.getAsLong();
        List<RetrievedChunk> candidates;
        List<RetrievalEvidence> evidence;
        if (strategy == RetrievalStrategy.VECTOR) {
            candidates = vector.search(corpusId, question, properties.retrieval().vectorCandidates()); evidence = simple(candidates);
        } else if (strategy == RetrievalStrategy.BM25) {
            candidates = bm25.search(corpusId, question, properties.retrieval().bm25Candidates()); evidence = simple(candidates);
        } else {
            var v = vector.search(corpusId, question, properties.retrieval().vectorCandidates()); var b = bm25.search(corpusId, question, properties.retrieval().bm25Candidates());
            var fused = fuse(v, b); evidence = fused.evidence(); candidates = fused.chunks();
            if (strategy == RetrievalStrategy.HYBRID_RERANK && !candidates.isEmpty()) {
                long rerankStart = nanoTime.getAsLong();
                var selected = candidates.subList(0, Math.min(properties.retrieval().rerankCandidates(), candidates.size()));
                var scored = models.rerank(question, selected.stream().map(c -> new LocalModels.Candidate(c.chunkId(), c.text())).toList());
                var scores = scored.results().stream().collect(Collectors.toMap(LocalModels.ScoredCandidate::chunkId, LocalModels.ScoredCandidate::score));
                candidates = selected.stream().sorted(Comparator.comparingDouble((RetrievedChunk c) -> scores.get(c.chunkId())).reversed().thenComparing(c -> c.chunkId().toString())).toList();
                evidence = evidence.stream().map(e -> scores.containsKey(e.chunkId()) ? new RetrievalEvidence(e.chunkId(), e.vectorRank(), e.bm25Rank(), e.rrfScore(), scores.get(e.chunkId())) : e).toList();
                return result(strategy, candidates, evidence, start, rerankStart);
            }
        }
        return result(strategy, candidates, evidence, start, null);
    }

    private RetrievalResult result(RetrievalStrategy strategy, List<RetrievedChunk> candidates, List<RetrievalEvidence> evidence, long start, Long rerankStart) {
        List<RetrievedChunk> base = candidates.stream().limit(properties.retrieval().selectedChunks()).toList();
        List<RetrievedChunk> selected = java.util.stream.IntStream.range(0, base.size()).mapToObj(i -> { var c=base.get(i); return new RetrievedChunk(c.chunkId(),c.documentId(),c.text(),c.sourceName(),c.pageStart(),c.pageEnd(),c.section(),c.score(),i+1); }).toList();
        long end = nanoTime.getAsLong();
        // Intervalos exclusivos: a recuperação termina onde a reordenação começa.
        long retrievalMs = ((rerankStart == null ? end : rerankStart) - start) / 1_000_000;
        long rerankMs = rerankStart == null ? 0 : (end - rerankStart) / 1_000_000;
        return new RetrievalResult(strategy, candidates, selected, retrievalMs, rerankMs, evidence);
    }

    private static List<RetrievalEvidence> simple(List<RetrievedChunk> chunks) { return java.util.stream.IntStream.range(0,chunks.size()).mapToObj(i -> new RetrievalEvidence(chunks.get(i).chunkId(), i+1, null, 0, null)).toList(); }
    private record Fused(List<RetrievedChunk> chunks, List<RetrievalEvidence> evidence) { }
    private Fused fuse(List<RetrievedChunk> vector, List<RetrievedChunk> bm25) {
        Map<UUID, RetrievedChunk> chunks = new LinkedHashMap<>(); Map<UUID,Integer> vr = new HashMap<>(), br = new HashMap<>();
        for (int i=0;i<vector.size();i++){ chunks.putIfAbsent(vector.get(i).chunkId(), vector.get(i)); vr.put(vector.get(i).chunkId(),i+1); }
        for (int i=0;i<bm25.size();i++){ chunks.putIfAbsent(bm25.get(i).chunkId(), bm25.get(i)); br.put(bm25.get(i).chunkId(),i+1); }
        var sorted = chunks.values().stream().sorted(Comparator.comparingDouble((RetrievedChunk c)->rrf(vr.get(c.chunkId()),br.get(c.chunkId()))).reversed().thenComparing(c->c.chunkId().toString())).toList();
        var evidence=sorted.stream().map(c->new RetrievalEvidence(c.chunkId(),vr.get(c.chunkId()),br.get(c.chunkId()),rrf(vr.get(c.chunkId()),br.get(c.chunkId())),null)).toList();
        return new Fused(sorted, evidence);
    }
    private double rrf(Integer v,Integer b){return (v==null?0:1.0/(properties.retrieval().rrfRankConstant()+v))+(b==null?0:1.0/(properties.retrieval().rrfRankConstant()+b));}
}
