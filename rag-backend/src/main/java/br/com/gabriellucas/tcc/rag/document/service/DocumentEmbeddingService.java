package br.com.gabriellucas.tcc.rag.document.service;

import java.time.Instant;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.document.repository.ChunkEmbeddingRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentChunkRepository;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;

/** Coordena inferência fora de transação e persistência dos vetores de um documento. */
@Service
@ConditionalOnBean(EmbeddingModel.class)
public class DocumentEmbeddingService {
    private final EmbeddingModel model;
    private final DocumentChunkRepository chunks;
    private final ChunkEmbeddingRepository embeddings;
    private final RagProperties properties;

    public DocumentEmbeddingService(EmbeddingModel model, DocumentChunkRepository chunks,
                                    ChunkEmbeddingRepository embeddings, RagProperties properties) {
        this.model = model;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.properties = properties;
    }

    /** Indexa os chunks existentes, substituindo com segurança o vetor do mesmo chunk. */
    public void index(UUID documentId) {
        var config = properties.embedding();
        if (!config.enabled()) throw new IllegalStateException("Embeddings estão desabilitados");
        for (var chunk : chunks.findByDocumentIdOrderByOrdinalAsc(documentId)) {
            var vector = model.embed(chunk.getText()).content().vector();
            embeddings.upsert(chunk.getId(), vector, config.model(), null, Instant.now());
        }
    }
}
