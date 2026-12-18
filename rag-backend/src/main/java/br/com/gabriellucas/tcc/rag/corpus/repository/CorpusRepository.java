package br.com.gabriellucas.tcc.rag.corpus.repository;

import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CorpusRepository extends JpaRepository<Corpus, String> {
}
