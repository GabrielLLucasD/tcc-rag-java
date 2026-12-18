package br.com.gabriellucas.tcc.rag.query.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.corpus.repository.CorpusRepository;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.query.dto.SnapshotUsage;
import br.com.gabriellucas.tcc.rag.query.entity.QueryStatus;
import br.com.gabriellucas.tcc.rag.query.entity.RagQuery;
import br.com.gabriellucas.tcc.rag.query.repository.RagQueryRepository;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievalResult;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievedChunk;
import br.com.gabriellucas.tcc.rag.retrieval.service.RetrievalService;
import br.com.gabriellucas.tcc.rag.testsupport.TestRagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QueryServiceMetricsTest {
    private final CorpusRepository corpora = mock(CorpusRepository.class);
    private final RagQueryRepository queries = mock(RagQueryRepository.class);
    private final RetrievalService retrieval = mock(RetrievalService.class);
    private final LocalModels models = mock(LocalModels.class);
    private final GenerationService generation = mock(GenerationService.class);
    private final Map<UUID, RagQuery> saved = new HashMap<>();
    private QueryService service;

    @BeforeEach
    void setup() {
        var corpus = mock(Corpus.class);
        when(corpus.getId()).thenReturn("astronomia");
        when(corpora.findById("astronomia")).thenReturn(Optional.of(corpus));
        when(queries.save(any(RagQuery.class))).thenAnswer(call -> {
            RagQuery query = call.getArgument(0);
            saved.put(query.getId(), query);
            return query;
        });
        when(queries.findById(any(UUID.class))).thenAnswer(call -> Optional.ofNullable(saved.get(call.getArgument(0))));
        when(models.encode(anyString(), eq(LocalModels.Tokenizer.GENERATION))).thenReturn(new long[50]);
        var properties = TestRagProperties.chunking(350, 50);
        service = new QueryService(corpora, queries, new QueryStateService(queries), retrieval,
                new ContextBuilder(models, properties), generation, new PromptTemplate(), models, properties);
    }

    @Test
    void storesUsageAndTimingsAndHistoryDoesNotGenerateAgain() {
        withEvidence();
        when(generation.generate(anyString())).thenReturn(new GenerationService.Generated(
                "A Terra orbita o Sol.", "qwen3:8b-revision", " A Terra orbita o Sol. ",
                new SnapshotUsage(120, 9), 17));

        var result = service.ask("astronomia", "Qual estrela a Terra orbita?", RetrievalStrategy.HYBRID);
        var snapshot = result.snapshot();

        assertThat(result.status()).isEqualTo(QueryStatus.SUCCEEDED);
        assertThat(snapshot.usage()).isEqualTo(new SnapshotUsage(120, 9));
        assertThat(snapshot.timings().retrievalMs()).isEqualTo(5);
        assertThat(snapshot.timings().rerankMs()).isZero();
        assertThat(snapshot.timings().generationMs()).isEqualTo(17);
        assertThat(snapshot.timings().totalMs()).isNotNull().isNotNegative();
        assertThat(snapshot.rawOutput()).isEqualTo(" A Terra orbita o Sol. ");
        assertThat(snapshot.model()).isEqualTo(result.model()).isEqualTo("qwen3:8b-revision");
        verify(generation).generate(snapshot.prompt());
        assertThat(service.get(result.id())).isEqualTo(result);
        verifyNoMoreInteractions(generation);
        assertThat(saved.get(result.id()).getSnapshot()).isEqualTo(snapshot);
    }

    @Test
    void noContextAbstainsWithoutInventingGenerationOrTokenUsage() {
        when(retrieval.search(anyString(), anyString(), any())).thenReturn(
                new RetrievalResult(RetrievalStrategy.HYBRID, List.of(), List.of(), 5, 0, List.of()));

        var result = service.ask("astronomia", "Pergunta sem evidências", RetrievalStrategy.HYBRID);

        assertThat(result.abstained()).isTrue();
        assertThat(result.answer()).isEqualTo(QueryService.ABSTENTION);
        assertThat(result.snapshot().usage()).isNull();
        assertThat(result.snapshot().timings().generationMs()).isNull();
        assertThat(result.snapshot().timings().totalMs()).isNotNull().isNotNegative();
        assertThat(result.snapshot().prompt()).isNull();
        assertThat(result.model()).isNull();
        assertThat(result.snapshot().model()).isNull();
        verifyNoInteractions(generation);
    }

    @Test
    void unavailableProviderCountsRemainNullInStoredSnapshot() {
        withEvidence();
        when(generation.generate(anyString())).thenReturn(
                new GenerationService.Generated("Resposta", "qwen3:8b", "Resposta", null, 1));

        var result = service.ask("astronomia", "Pergunta", RetrievalStrategy.HYBRID);

        assertThat(result.snapshot().usage()).isNull();
        assertThat(result.snapshot().timings().generationMs()).isEqualTo(1);
    }

    @Test
    void generationFailureIsStoredAsFailureRatherThanASuccessfulMeasurement() {
        withEvidence();
        when(generation.generate(anyString())).thenThrow(new IllegalStateException("Gerador indisponível"));

        assertThatIllegalStateException().isThrownBy(() -> service.ask("astronomia", "Pergunta", RetrievalStrategy.HYBRID))
                .withMessage("Gerador indisponível");

        assertThat(saved.values()).singleElement().satisfies(query -> {
            assertThat(query.getStatus()).isEqualTo(QueryStatus.FAILED);
            assertThat(query.getErrorMessage()).isEqualTo("Gerador indisponível");
            assertThat(query.getSnapshot().usage()).isNull();
        });
    }

    private void withEvidence() {
        var chunk = new RetrievedChunk(UUID.randomUUID(), UUID.randomUUID(), "A Terra orbita o Sol.",
                "astronomia.pdf", 1, 1, null, 1, 1);
        when(retrieval.search(anyString(), anyString(), any())).thenReturn(
                new RetrievalResult(RetrievalStrategy.HYBRID, List.of(chunk), List.of(chunk), 5, 0, List.of()));
    }
}
