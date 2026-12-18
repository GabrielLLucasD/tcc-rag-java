package br.com.gabriellucas.tcc.rag.query.service;

import java.time.Instant;
import java.util.UUID;
import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.corpus.repository.CorpusRepository;
import br.com.gabriellucas.tcc.rag.query.dto.*;
import br.com.gabriellucas.tcc.rag.query.entity.RagQuery;
import br.com.gabriellucas.tcc.rag.query.repository.RagQueryRepository;
import br.com.gabriellucas.tcc.rag.query.service.ContextBuilder.BuiltContext;
import br.com.gabriellucas.tcc.rag.retrieval.RetrievalStrategy;
import br.com.gabriellucas.tcc.rag.retrieval.dto.RetrievalResult;
import br.com.gabriellucas.tcc.rag.retrieval.service.RetrievalService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import dev.langchain4j.model.chat.ChatModel;

@Service
@ConditionalOnBean({ChatModel.class, dev.langchain4j.model.embedding.EmbeddingModel.class})
public class QueryService {
    static final String ABSTENTION = "Não há informação suficiente no contexto fornecido.";
    private final CorpusRepository corpora; private final RagQueryRepository queries; private final QueryStateService states;
    private final RetrievalService retrieval; private final ContextBuilder context; private final GenerationService generation; private final PromptTemplate promptTemplate; private final LocalModels models; private final RagProperties properties;
    public QueryService(CorpusRepository corpora, RagQueryRepository queries, QueryStateService states, RetrievalService retrieval, ContextBuilder context, GenerationService generation, PromptTemplate promptTemplate, LocalModels models, RagProperties properties) {
        this.corpora=corpora; this.queries=queries; this.states=states; this.retrieval=retrieval; this.context=context; this.generation=generation; this.promptTemplate=promptTemplate; this.models=models; this.properties=properties;
    }
    public QueryResponse ask(String corpusId, String question, RetrievalStrategy strategy) {
        if (question==null || question.isBlank() || question.length()>2000 || strategy==null) throw new IllegalArgumentException("Pergunta e estratégia são obrigatórias");
        var corpus=corpora.findById(corpusId).orElseThrow(() -> new IllegalArgumentException("Corpus não encontrado: "+corpusId));
        var query=states.start(new RagQuery(UUID.randomUUID(), corpus, question, strategy, Instant.now()));
        long total=System.nanoTime();
        try {
            RetrievalResult found=retrieval.search(corpusId,question,strategy);
            BuiltContext built=context.build(question,found.selected());
            if (built.chunks().isEmpty()) {
                var snapshot=baseSnapshot(found,built,null,null,elapsed(total));
                var done=states.succeed(query.getId(),ABSTENTION,true,null,snapshot);
                return response(done,corpusId);
            }
            String prompt=promptTemplate.render(question,built.text());
            if (models.encode(prompt, LocalModels.Tokenizer.GENERATION).length>properties.generation().contextWindow()-properties.generation().maxOutputTokens()) throw new IllegalArgumentException("Prompt excede a janela de contexto");
            var generated=generation.generate(prompt);
            boolean abstained=normalize(generated.answer()).equals(normalize(ABSTENTION));
            var snapshot=baseSnapshot(found,built,prompt,generated,elapsed(total));
            var done=states.succeed(query.getId(),generated.answer(),abstained,generated.model(),snapshot);
            return response(done,corpusId);
        } catch (RuntimeException failure) { states.fail(query.getId(),failure.getMessage()); throw failure; }
    }
    @Transactional(readOnly=true) public QueryResponse get(UUID id) { var q=states.getRequired(id); return response(q,q.getCorpus().getId()); }
    private QuerySnapshot baseSnapshot(RetrievalResult r, BuiltContext b, String prompt,
            GenerationService.Generated generated, long totalMs) {
        var p = properties;
        return new QuerySnapshot(QuerySnapshot.CURRENT_VERSION,
                r.candidates().stream().map(c -> new SnapshotChunk(c.chunkId(), c.documentId(), c.text(),
                        c.sourceName(), c.pageStart(), c.pageEnd(), c.section(), c.score(), c.rank())).toList(),
                b.chunks().stream().map(c -> new SnapshotChunk(c.chunkId(), c.documentId(), c.text(),
                        c.sourceName(), c.pageStart(), c.pageEnd(), c.section(), c.score(), c.rank())).toList(),
                prompt, generated == null ? null : generated.model(), null,
                new SnapshotParameters(r.strategy().name(), p.retrieval().vectorCandidates(),
                        p.retrieval().bm25Candidates(), p.retrieval().rerankCandidates(),
                        p.retrieval().selectedChunks(), p.generation().maxContextTokens(),
                        p.generation().temperature(), p.generation().thinking(),
                        p.generation().contextWindow(), p.generation().maxOutputTokens(),
                        p.retrieval().rrfRankConstant()),
                new SnapshotTimings(r.retrievalMs(), r.rerankMs(),
                        generated == null ? null : generated.generationMs(), totalMs),
                generated == null ? null : generated.usage(),
                generated == null ? null : generated.rawOutput());
    }
    private static long elapsed(long start) { return (System.nanoTime() - start) / 1_000_000; }
    private QueryResponse response(RagQuery q,String corpusId) { return new QueryResponse(q.getId(),corpusId,q.getQuestion(),q.getStrategy(),q.getStatus(),q.getAnswer(),q.isAbstained(),q.getModel(),q.getCreatedAt(),q.getFinishedAt(),q.getErrorMessage(),q.getSnapshot()); }
    private static String normalize(String text){return text==null?"":java.text.Normalizer.normalize(text.trim(),java.text.Normalizer.Form.NFC).replaceAll("\\s+"," ");}
}
