package br.com.gabriellucas.tcc.rag.localmodel;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import java.util.List;
import java.util.UUID;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels.*;
import br.com.gabriellucas.tcc.rag.shared.error.InvalidRequestException;
import br.com.gabriellucas.tcc.rag.shared.error.ServiceUnavailableException;
import org.junit.jupiter.api.Test;

class LocalModelServiceTest {
    private final ModelEngine engine = mock(ModelEngine.class);
    private final LocalModelService service = new LocalModelService(true, () -> engine);
    private final Candidate one = new Candidate(UUID.randomUUID(), "A Terra orbita o Sol.");
    private final Candidate two = new Candidate(UUID.randomUUID(), "Frutas e verduras.");

    @Test void preservesIdsAndRawScores() {
        when(engine.pairLength(anyString(), anyString())).thenReturn(1024);
        when(engine.score("Qual estrela?", List.of(one.text(), two.text()))).thenReturn(List.of(3.2, -1.5));
        when(engine.revision()).thenReturn("revision");
        var result = service.rerank("Qual estrela?", List.of(one, two));
        assertThat(result.results()).containsExactly(new ScoredCandidate(one.chunkId(), 3.2), new ScoredCandidate(two.chunkId(), -1.5));
        assertThat(result.revision()).isEqualTo("revision");
    }

    @Test void rejectsOversizedPairBeforeAnyInference() {
        when(engine.pairLength(anyString(), eq(one.text()))).thenReturn(1024);
        when(engine.pairLength(anyString(), eq(two.text()))).thenReturn(1025);
        assertThatThrownBy(() -> service.rerank("?", List.of(one, two)))
                .isInstanceOf(InvalidRequestException.class).hasMessageContaining("1024");
        verify(engine, never()).score(anyString(), anyList());
    }

    @Test void rejectsDuplicatesAndInvalidCountsBeforeLoading() {
        assertThatThrownBy(() -> service.rerank("?", List.of(one, one))).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.rerank("?", List.of())).isInstanceOf(InvalidRequestException.class);
        var tooMany = java.util.stream.IntStream.range(0, 21).mapToObj(i -> new Candidate(UUID.randomUUID(), "texto")).toList();
        assertThatThrownBy(() -> service.rerank("?", tooMany)).isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(engine);
    }

    @Test void rejectsMissingAndNonFiniteScores() {
        when(engine.score(anyString(), anyList())).thenReturn(List.of());
        assertThatThrownBy(() -> service.rerank("?", List.of(one))).isInstanceOf(ServiceUnavailableException.class);
        when(engine.score(anyString(), anyList())).thenReturn(List.of(Double.NaN));
        assertThatThrownBy(() -> service.rerank("?", List.of(one))).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test void batchesTwentyCandidatesByTwo() {
        var candidates = java.util.stream.IntStream.range(0, 20).mapToObj(i -> new Candidate(UUID.randomUUID(), "trecho " + i)).toList();
        when(engine.score(anyString(), anyList())).thenReturn(List.of(0.0, 1.0));
        assertThat(service.rerank("?", candidates).results()).hasSize(20);
        verify(engine, times(10)).score(anyString(), anyList());
    }

    @Test void disabledServiceNeverLoadsResources() {
        var disabled = new LocalModelService(false, () -> { throw new AssertionError("Não carregar"); });
        assertThatThrownBy(() -> disabled.encode("texto", Tokenizer.EMBEDDING)).isInstanceOf(ServiceUnavailableException.class);
        disabled.close();
    }

    @Test void loadsOnceAndClosesResources() {
        var loads = new java.util.concurrent.atomic.AtomicInteger();
        var local = new LocalModelService(true, () -> { loads.incrementAndGet(); return engine; });
        when(engine.encode(anyString(), any())).thenReturn(new long[] {1,2});
        local.encode("texto", Tokenizer.EMBEDDING);
        local.encode("texto", Tokenizer.GENERATION);
        local.close();
        local.close();
        assertThat(loads.get()).isOne();
        verify(engine).close();
        assertThatThrownBy(() -> local.encode("texto", Tokenizer.EMBEDDING)).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test void absentFilesBecomeDependencyError() {
        var broken = new LocalModelService(true, () -> { throw new IllegalStateException("arquivo ausente"); });
        assertThatThrownBy(() -> broken.encode("texto", Tokenizer.EMBEDDING)).isInstanceOf(ServiceUnavailableException.class);
    }
}
