package br.com.gabriellucas.tcc.rag.query.service;

import java.time.Instant;
import java.util.UUID;

import br.com.gabriellucas.tcc.rag.query.dto.QuerySnapshot;
import br.com.gabriellucas.tcc.rag.query.entity.QueryStatus;
import br.com.gabriellucas.tcc.rag.query.entity.RagQuery;
import br.com.gabriellucas.tcc.rag.query.repository.RagQueryRepository;
import br.com.gabriellucas.tcc.rag.shared.error.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transições de estado de {@link RagQuery} em transações curtas, sem chamadas de rede.
 * A tarefa 08 coordena recuperação, contexto e geração usando estes blocos reutilizáveis.
 */
@Service
public class QueryStateService {

    private final RagQueryRepository queries;

    public QueryStateService(RagQueryRepository queries) {
        this.queries = queries;
    }

    @Transactional(readOnly = true)
    public RagQuery getRequired(UUID id) {
        return queries.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Consulta não encontrada: " + id));
    }

    /** Persiste a consulta recém-criada no estado RUNNING. */
    @Transactional
    public RagQuery start(RagQuery query) {
        if (query.getStatus() != QueryStatus.RUNNING) {
            throw new IllegalStateException("Consulta nova deve iniciar em RUNNING; estado atual: "
                    + query.getStatus());
        }
        return queries.save(query);
    }

    /** RUNNING → SUCCEEDED com resposta, omissão, modelo e snapshot final. */
    @Transactional
    public RagQuery succeed(UUID id, String answer, boolean abstained, String model,
                            QuerySnapshot snapshot) {
        RagQuery query = getRequired(id);
        requireRunning(query);
        query.complete(answer, abstained, model, snapshot, Instant.now());
        return queries.save(query);
    }

    /** RUNNING → FAILED persistindo o motivo. */
    @Transactional
    public RagQuery fail(UUID id, String errorMessage) {
        RagQuery query = getRequired(id);
        requireRunning(query);
        query.fail(errorMessage, Instant.now());
        return queries.save(query);
    }

    private void requireRunning(RagQuery query) {
        if (query.getStatus() != QueryStatus.RUNNING) {
            throw new IllegalStateException("Consulta " + query.getId()
                    + " não está em RUNNING; estado atual: " + query.getStatus());
        }
    }
}