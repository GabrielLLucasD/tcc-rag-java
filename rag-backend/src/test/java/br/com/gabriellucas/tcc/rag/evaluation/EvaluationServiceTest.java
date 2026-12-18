package br.com.gabriellucas.tcc.rag.evaluation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.net.URI;
import java.time.*;
import java.util.*;
import br.com.gabriellucas.tcc.rag.query.entity.*;
import br.com.gabriellucas.tcc.rag.query.dto.*;
import br.com.gabriellucas.tcc.rag.query.repository.RagQueryRepository;
import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class EvaluationServiceTest {
    final RagQueryRepository queries=mock(RagQueryRepository.class);
    final EvaluationStore store=mock(EvaluationStore.class);
    final OllamaJudgeClient client=mock(OllamaJudgeClient.class);
    final UUID queryId=UUID.randomUUID();
    EvaluationService service() throws Exception {
        return new EvaluationService(queries,store,client,new EvaluationProperties(true,URI.create("http://localhost:11434"),"gemma3:4b",16384,4096,Duration.ofSeconds(60),42));
    }
    void query(boolean abstained) {
        var q=new RagQuery(queryId,mock(Corpus.class),"Qual estrela a Terra orbita?",RetrievalStrategy.BM25,Instant.now());
        var chunk=new SnapshotChunk(UUID.randomUUID(),UUID.randomUUID(),"A Terra orbita o Sol.","artigo.pdf",1,1,null,1,1);
        var snapshot=new QuerySnapshot(1,List.of(),List.of(chunk),"prompt original","qwen3:8b",null,null,null,null,null);
        q.complete("A Terra orbita o Sol.",abstained,"qwen3:8b",snapshot,Instant.now());
        when(queries.findById(queryId)).thenReturn(Optional.of(q));
        when(store.get(any())).thenReturn(Map.of());
        when(client.get("/api/tags")).thenReturn("{\"models\":[{\"name\":\"gemma3:4b\",\"digest\":\"abc123\"}]}");
        when(client.get("/api/version")).thenReturn("{\"version\":\"test\"}");
    }
    @Test void abstentionIsNotScoredAndDoesNotCallJudge() throws Exception {
        query(true); service().evaluate(queryId);
        verify(store).finish(any(),eq("NOT_SCORABLE"),isNull(),isNull(),anyMap());
        verifyNoInteractions(client);
    }
    @Test void truncatedResponseFailsWithNullScoreAndPreservesRawOutput() throws Exception {
        query(false);
        when(client.chat(any())).thenReturn("{\"done\":true,\"done_reason\":\"length\",\"message\":{\"content\":\"{}\"}}");
        service().evaluate(queryId);
        verify(store).finish(any(),eq("FAILED"),isNull(),contains("truncada"),argThat(m -> m.containsKey("rawResponse")));
    }
    @Test void successUsesSentContextAndHidesStrategyFromJudge() throws Exception {
        query(false);
        String content="{\"claims\":[{\"statement\":\"A Terra orbita o Sol.\",\"verdict\":\"SUPPORTED\",\"evidence\":\"A Terra orbita o Sol.\",\"reason\":\"Explícito\"}]}";
        when(client.chat(any())).thenReturn(new ObjectMapper().writeValueAsString(Map.of("done",true,"done_reason","stop","model","gemma3:4b","message",Map.of("content",content))));
        service().evaluate(queryId);
        verify(store).finish(any(),eq("SUCCEEDED"),eq(1.0),isNull(),anyMap());
        var request=ArgumentCaptor.forClass(String.class); verify(client).chat(request.capture());
        assertThat(request.getValue()).contains("A Terra orbita o Sol.","artigo.pdf").doesNotContain("BM25","qwen3:8b","prompt original");
    }
    @Test void transportFailureIsRecordedRatherThanBecomingZero() throws Exception {
        query(false); when(client.chat(any())).thenThrow(new IllegalStateException("offline"));
        service().evaluate(queryId);
        verify(store).finish(any(),eq("FAILED"),isNull(),eq("offline"),anyMap());
    }
}
