package br.com.gabriellucas.tcc.rag.localmodel;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.shared.error.InvalidRequestException;
import br.com.gabriellucas.tcc.rag.shared.error.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Carrega uma única instância sob demanda e serializa acesso aos recursos nativos. */
public final class LocalModelService implements LocalModels, AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(LocalModelService.class);
    private final boolean enabled;
    private final Supplier<ModelEngine> factory;
    private ModelEngine engine;
    private boolean closed;

    public LocalModelService(RagProperties.LocalModels config) {
        this(config.enabled(), () -> new NativeModelEngine(Path.of(config.directory()), config.threads()));
    }

    LocalModelService(boolean enabled, Supplier<ModelEngine> factory) {
        this.enabled = enabled;
        this.factory = factory;
    }

    @Override
    public synchronized long[] encode(String text, Tokenizer tokenizer) {
        if (text == null || tokenizer == null) throw invalid("Texto e tokenizador são obrigatórios");
        return execute(() -> model().encode(text, tokenizer));
    }

    @Override
    public synchronized String decode(long[] tokens, Tokenizer tokenizer) {
        if (tokens == null || tokenizer == null) throw invalid("Tokens e tokenizador são obrigatórios");
        for (long token : tokens) if (token < 0) throw invalid("Token negativo");
        return execute(() -> model().decode(tokens.clone(), tokenizer));
    }

    @Override
    public synchronized RerankResult rerank(String question, List<Candidate> candidates) {
        if (question == null || question.isBlank() || question.length() > 2000
                || candidates == null || candidates.isEmpty() || candidates.size() > 20) {
            throw invalid("Informe pergunta e de 1 a 20 candidatos");
        }
        var ids = new HashSet<UUID>();
        for (Candidate candidate : candidates) {
            if (candidate == null || candidate.chunkId() == null || candidate.text() == null
                    || candidate.text().isBlank() || !ids.add(candidate.chunkId())) {
                throw invalid("Candidatos devem ter texto e IDs únicos");
            }
        }
        List<Candidate> copy = List.copyOf(candidates);
        return execute(() -> {
            var resource = model();
            for (Candidate candidate : copy) {
                if (resource.pairLength(question, candidate.text()) > 1024) {
                    throw invalid("Par pergunta/trecho excede 1024 tokens, incluindo especiais");
                }
            }
            var results = new ArrayList<ScoredCandidate>();
            for (int start = 0; start < copy.size(); start += 2) {
                var batch = copy.subList(start, Math.min(start + 2, copy.size()));
                var scores = resource.score(question, batch.stream().map(Candidate::text).toList());
                if (scores == null || scores.size() != batch.size()) throw new IllegalStateException("Quantidade de scores inválida");
                for (int i = 0; i < scores.size(); i++) {
                    if (scores.get(i) == null || !Double.isFinite(scores.get(i))) throw new IllegalStateException("Score inválido");
                    results.add(new ScoredCandidate(batch.get(i).chunkId(), scores.get(i)));
                }
            }
            return new RerankResult(results, "BAAI/bge-reranker-v2-m3", resource.revision());
        });
    }

    private ModelEngine model() {
        if (!enabled || closed) throw new ServiceUnavailableException("Modelos locais desabilitados ou encerrados");
        if (engine == null) engine = factory.get();
        return engine;
    }

    private <T> T execute(Supplier<T> action) {
        try {
            return action.get();
        } catch (InvalidRequestException | ServiceUnavailableException error) {
            throw error;
        } catch (RuntimeException | LinkageError error) {
            log.error("Falha nos modelos locais", error);
            throw new ServiceUnavailableException("Modelos locais indisponíveis; confira os arquivos preparados e as bibliotecas nativas");
        }
    }

    private static InvalidRequestException invalid(String message) { return new InvalidRequestException(message); }

    @Override
    public synchronized void close() {
        closed = true;
        if (engine != null) { engine.close(); engine = null; }
    }
}
