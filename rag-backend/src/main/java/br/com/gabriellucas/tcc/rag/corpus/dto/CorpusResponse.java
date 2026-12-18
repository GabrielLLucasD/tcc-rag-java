package br.com.gabriellucas.tcc.rag.corpus.dto;

import br.com.gabriellucas.tcc.rag.corpus.entity.Corpus;

public record CorpusResponse(String id, String name, String description) {

    public static CorpusResponse from(Corpus corpus) {
        return new CorpusResponse(corpus.getId(), corpus.getName(), corpus.getDescription());
    }
}
