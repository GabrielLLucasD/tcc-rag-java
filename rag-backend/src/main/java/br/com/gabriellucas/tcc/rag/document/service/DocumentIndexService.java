package br.com.gabriellucas.tcc.rag.document.service;

import java.util.UUID;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentChunkRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.retrieval.bm25.LuceneIndex;
import org.springframework.stereotype.Service;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import dev.langchain4j.model.embedding.EmbeddingModel;

@Service
@ConditionalOnBean(EmbeddingModel.class)
public class DocumentIndexService {
    private final DocumentStateService states;
    private final DocumentChunkRepository chunks;
    private final DocumentRepository documents;
    private final DocumentEmbeddingService embeddings;
    private final LuceneIndex lucene;

    public DocumentIndexService(DocumentStateService states, DocumentChunkRepository chunks, DocumentRepository documents,
            DocumentEmbeddingService embeddings, LuceneIndex lucene) {
        this.states = states; this.chunks = chunks; this.documents = documents; this.embeddings = embeddings; this.lucene = lucene;
    }

    public synchronized void index(UUID documentId) {
        var document = states.beginIndexing(documentId);
        var documentChunks = chunks.findByDocumentIdOrderByOrdinalAsc(documentId);
        try {
            embeddings.index(documentId);
            lucene.index(document.getCorpus().getId(), documentChunks);
            states.markReady(documentId);
            // Só torna os documentos elegíveis depois da transição READY.
            lucene.publish(document.getCorpus().getId(), documentId, documentChunks);
        } catch (RuntimeException failure) {
            states.markFailed(documentId, failure.getMessage());
            throw failure;
        }
    }

    public synchronized void rebuild(String corpusId) {
        for (var document : documents.findByCorpusIdOrderByCreatedAtAscIdAsc(corpusId)) {
            if (document.getStatus().name().equals("READY")) {
                lucene.publish(corpusId, document.getId(), chunks.findByDocumentIdOrderByOrdinalAsc(document.getId()));
            }
        }
    }
}
