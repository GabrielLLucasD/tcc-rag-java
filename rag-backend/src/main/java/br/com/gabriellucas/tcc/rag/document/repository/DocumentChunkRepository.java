package br.com.gabriellucas.tcc.rag.document.repository;

import java.util.List;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.document.entity.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, UUID> {

    /** Ordem estável de trechos para recuperação, reindexação e contagem. */
    @EntityGraph(attributePaths = "document")
    List<DocumentChunk> findByDocumentIdOrderByOrdinalAsc(UUID documentId);

    long countByDocumentId(UUID documentId);
}
