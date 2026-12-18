package br.com.gabriellucas.tcc.rag.corpus.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.gabriellucas.tcc.rag.corpus.dto.CorpusResponse;
import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import br.com.gabriellucas.tcc.rag.corpus.repository.CorpusRepository;
import br.com.gabriellucas.tcc.rag.shared.error.ResourceNotFoundException;

@Service
public class CorpusService {
    private final CorpusRepository repository;

    public CorpusService(CorpusRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<CorpusResponse> list() {
        return repository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(CorpusResponse::from)
                .toList();
    }

    /** Consulta obrigatória por id; lança 404 quando o corpus não existe. */
    @Transactional(readOnly = true)
    public Corpus getRequired(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Corpus não encontrado: " + id));
    }
}
