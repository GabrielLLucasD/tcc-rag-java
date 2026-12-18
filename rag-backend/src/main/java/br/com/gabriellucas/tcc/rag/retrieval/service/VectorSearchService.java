package br.com.gabriellucas.tcc.rag.retrieval.service;

import java.util.List;

import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.document.repository.ChunkEmbeddingRepository;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievedChunk;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;

/** Busca vetorial read-only; não altera estado do documento nem cria índices. */
@Service
@ConditionalOnBean(EmbeddingModel.class)
public class VectorSearchService {
    private final EmbeddingModel model;
    private final ChunkEmbeddingRepository embeddings;
    private final RagProperties properties;

    public VectorSearchService(EmbeddingModel model, ChunkEmbeddingRepository embeddings,
                               RagProperties properties) {
        this.model = model;
        this.embeddings = embeddings;
        this.properties = properties;
    }

    public List<RetrievedChunk> search(String corpusId, String question, int limit) {
        if (corpusId == null || corpusId.isBlank() || question == null || question.isBlank())
            throw new IllegalArgumentException("Corpus e pergunta são obrigatórios");
        if (limit < 1) throw new IllegalArgumentException("O limite deve ser positivo");
        int bounded = Math.min(limit, 20);
        var vector = model.embed(question).content().vector();
        var rows = embeddings.search(corpusId, vector, bounded);
        return java.util.stream.IntStream.range(0, rows.size()).mapToObj(index -> {
            var row = rows.get(index);
            return new RetrievedChunk(row.chunkId(), row.documentId(), row.text(), row.sourceName(),
                    row.pageStart(), row.pageEnd(), row.section(), 1.0 - row.distance(), index + 1);
        }).toList();
    }
}
