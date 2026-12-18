package br.com.gabriellucas.tcc.rag.query.repository;

import java.util.List;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.query.entity.QueryStatus;
import br.com.gabriellucas.tcc.rag.query.entity.RagQuery;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RagQueryRepository extends JpaRepository<RagQuery, UUID> {

    /** Para recuperar consultas RUNNING abandonadas (limpeza/auditoria futuras). */
    List<RagQuery> findByStatus(QueryStatus status);
}