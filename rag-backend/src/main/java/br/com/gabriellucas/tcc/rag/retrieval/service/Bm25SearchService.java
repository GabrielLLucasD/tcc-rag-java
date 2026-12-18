package br.com.gabriellucas.tcc.rag.retrieval.service;

import java.util.List;
import br.com.gabriellucas.tcc.rag.retrieval.bm25.LuceneIndex;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievedChunk;
import org.springframework.stereotype.Service;

@Service
public class Bm25SearchService {
    private final LuceneIndex index;
    public Bm25SearchService(LuceneIndex index) { this.index = index; }
    public List<RetrievedChunk> search(String corpusId, String question, int limit) {
        var results = index.search(corpusId, question, limit);
        return java.util.stream.IntStream.range(0, results.size()).mapToObj(i -> {
            var r = results.get(i);
            return new RetrievedChunk(r.chunkId(), r.documentId(), r.text(), r.sourceName(), r.pageStart(),
                    r.pageEnd(), r.section(), r.score(), i + 1);
        }).toList();
    }
}
