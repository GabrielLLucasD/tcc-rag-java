package br.com.gabriellucas.tcc.rag.document.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.document.entity.Document;
import br.com.gabriellucas.tcc.rag.document.entity.DocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    /** Deduplicação por conteúdo dentro de um corpus (unique corpus_id + sha256). */
    Optional<Document> findByCorpusIdAndSha256(String corpusId, String sha256);

    /** Listagem por corpus com ordem estável, independente do banco. */
    List<Document> findByCorpusIdOrderByCreatedAtAscIdAsc(String corpusId);
    long countByCorpusIdAndStatus(String corpusId, DocumentStatus status);
}
