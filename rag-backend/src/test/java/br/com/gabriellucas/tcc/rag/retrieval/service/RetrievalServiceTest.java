package br.com.gabriellucas.tcc.rag.retrieval.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.*;
import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentStatus;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievedChunk;
import br.com.gabriellucas.tcc.rag.testsupport.TestRagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RetrievalServiceTest {
    private final VectorSearchService vector = mock(VectorSearchService.class);
    private final Bm25SearchService bm25 = mock(Bm25SearchService.class);
    private final LocalModels models = mock(LocalModels.class);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private RetrievalService service;
    private final UUID a = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final UUID b = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @BeforeEach void setup() {
        RagProperties p = TestRagProperties.chunking(350, 50);
        service = new RetrievalService(vector, bm25, models, documents, p);
        when(documents.countByCorpusIdAndStatus("astronomia", DocumentStatus.READY)).thenReturn(1L);
    }

    @Test void hybridCalculatesRrfAndKeepsEvidence() {
        when(vector.search("astronomia", "sol", 20)).thenReturn(List.of(chunk(a, 10), chunk(b, 9)));
        when(bm25.search("astronomia", "sol", 20)).thenReturn(List.of(chunk(b, 8), chunk(a, 7)));
        var result = service.search("astronomia", "sol", RetrievalStrategy.HYBRID);
        assertThat(result.candidates()).extracting(RetrievedChunk::chunkId).containsExactly(a, b);
        assertThat(result.selected()).hasSize(2);
        assertThat(result.evidence()).allMatch(e -> e.rrfScore() > 0);
        verifyNoInteractions(models);
    }

    @Test void rerankOnlyForHybridRerankAndCanChangeOrder() {
        when(vector.search(any(), any(), eq(20))).thenReturn(List.of(chunk(a, 1), chunk(b, 0.9)));
        when(bm25.search(any(), any(), eq(20))).thenReturn(List.of(chunk(a, 1), chunk(b, 0.9)));
        when(models.rerank(any(), any())).thenReturn(new LocalModels.RerankResult(
                List.of(new LocalModels.ScoredCandidate(b, 2), new LocalModels.ScoredCandidate(a, 1)), "model", "rev"));
        var result = service.search("astronomia", "sol", RetrievalStrategy.HYBRID_RERANK);
        assertThat(result.selected().getFirst().chunkId()).isEqualTo(b);
        assertThat(result.evidence()).anyMatch(e -> e.chunkId().equals(b) && e.rerankScore().equals(2.0));
        verify(models).rerank(any(), any());
    }

    @Test void emptyCandidatesDoNotCallReranker() {
        when(vector.search(any(), any(), eq(20))).thenReturn(List.of());
        when(bm25.search(any(), any(), eq(20))).thenReturn(List.of());
        assertThat(service.search("astronomia", "sol", RetrievalStrategy.HYBRID_RERANK).selected()).isEmpty();
        verifyNoInteractions(models);
    }

    @Test void retrievalTimingExcludesReranking() {
        var ticks = new java.util.ArrayDeque<>(List.of(0L, 5_000_000L, 12_000_000L));
        service = new RetrievalService(vector, bm25, models, documents,
                TestRagProperties.chunking(350, 50), ticks::removeFirst);
        when(vector.search("astronomia", "sol", 20)).thenReturn(List.of(chunk(a, 1)));
        when(bm25.search("astronomia", "sol", 20)).thenReturn(List.of());
        when(models.rerank(any(), any())).thenReturn(new LocalModels.RerankResult(
                List.of(new LocalModels.ScoredCandidate(a, 2)), "model", "rev"));

        var result = service.search("astronomia", "sol", RetrievalStrategy.HYBRID_RERANK);

        assertThat(result.retrievalMs()).isEqualTo(5);
        assertThat(result.rerankMs()).isEqualTo(7);
        assertThat(result.retrievalMs() + result.rerankMs()).isEqualTo(12);
        assertThat(ticks).isEmpty();
    }

    private static RetrievedChunk chunk(UUID id, double score) {
        return new RetrievedChunk(id, UUID.randomUUID(), id.toString(), "x.pdf", null, null, null, score, 1);
    }
}
