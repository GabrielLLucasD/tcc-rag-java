package br.com.gabriellucas.tcc.rag.document.service;

import java.util.UUID;

import br.com.gabriellucas.tcc.rag.document.entity.Document;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentStatus;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentRepository;
import br.com.gabriellucas.tcc.rag.document.repository.DocumentChunkRepository;
import br.com.gabriellucas.tcc.rag.shared.error.ConflictException;
import br.com.gabriellucas.tcc.rag.shared.error.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transições de estado de {@link Document} em transações curtas, reutilizadas pelas
 * tarefas de ingestão (04) e indexação (06). Não faz chamadas de rede nem inferência.
 */
@Service
public class DocumentStateService {

    private final DocumentRepository documents;
    private final DocumentChunkRepository chunks;

    public DocumentStateService(DocumentRepository documents, DocumentChunkRepository chunks) {
        this.documents = documents;
        this.chunks = chunks;
    }

    @Transactional(readOnly = true)
    public Document getRequired(UUID id) {
        return documents.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Documento não encontrado: " + id));
    }

    /** PROCESSING → EXTRACTED (fim da extração síncrona de texto). */
    @Transactional
    public Document markExtracted(UUID id) {
        Document document = getRequired(id);
        requireStatus(document, DocumentStatus.PROCESSING, "markExtracted");
        document.markExtracted();
        return documents.save(document);
    }

    /** EXTRACTED, READY ou FAILED com trechos → INDEXING. */
    @Transactional
    public Document beginIndexing(UUID id) {
        Document document = getRequired(id);
        if (document.getStatus() != DocumentStatus.EXTRACTED
                && document.getStatus() != DocumentStatus.READY
                && document.getStatus() != DocumentStatus.FAILED) {
            throw new ConflictException(
                    "Documento " + id + " não pode iniciar indexação no estado "
                            + document.getStatus() + "; esperado EXTRACTED, READY ou FAILED com trechos");
        }
        if (document.getStatus() == DocumentStatus.FAILED && chunks.countByDocumentId(id) == 0) {
            throw new ConflictException("Documento " + id + " não possui trechos para repetir a indexação");
        }
        document.markIndexing();
        return documents.save(document);
    }

    /** INDEXING → READY, somente após todos os trechos indexados com sucesso. */
    @Transactional
    public Document markReady(UUID id) {
        Document document = getRequired(id);
        requireStatus(document, DocumentStatus.INDEXING, "markReady");
        document.markReady();
        return documents.save(document);
    }

    /** Qualquer estado → FAILED, persistindo o motivo da falha. */
    @Transactional
    public Document markFailed(UUID id, String errorMessage) {
        Document document = getRequired(id);
        document.markFailed(errorMessage);
        return documents.save(document);
    }

    private void requireStatus(Document document, DocumentStatus expected, String operation) {
        if (document.getStatus() != expected) {
            throw new IllegalStateException("Documento " + document.getId() + " não pode executar "
                    + operation + " no estado " + document.getStatus() + "; esperado " + expected);
        }
    }
}
