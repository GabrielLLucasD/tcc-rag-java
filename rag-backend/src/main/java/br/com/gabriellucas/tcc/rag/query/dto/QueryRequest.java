package br.com.gabriellucas.tcc.rag.query.dto;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
public record QueryRequest(String question, RetrievalStrategy strategy) { }
