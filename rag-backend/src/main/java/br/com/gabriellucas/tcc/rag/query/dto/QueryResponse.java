package br.com.gabriellucas.tcc.rag.query.dto;
import java.time.Instant;
import java.util.UUID;
import br.com.gabriellucas.tcc.rag.query.entity.QueryStatus;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
public record QueryResponse(UUID id, String corpusId, String question, RetrievalStrategy strategy,
        QueryStatus status, String answer, boolean abstained, String model, Instant createdAt,
        Instant finishedAt, String errorMessage, QuerySnapshot snapshot) { }
