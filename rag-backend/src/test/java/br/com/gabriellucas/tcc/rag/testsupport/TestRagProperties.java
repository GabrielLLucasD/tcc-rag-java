package br.com.gabriellucas.tcc.rag.testsupport;

import java.net.URI;
import java.time.Duration;

import br.com.gabriellucas.tcc.rag.config.RagProperties;

/**
 * RagProperties de teste com os blocos padrão do application.yml e o rag.chunking
 * informado, para montar componentes que recebem a raiz validada como o Spring faz.
 */
public final class TestRagProperties {

    private TestRagProperties() {
    }

    /** Configuração com divisão em trechos de {@code maxTokens} e sobreposição {@code overlapTokens}. */
    public static RagProperties chunking(int maxTokens, int overlapTokens) {
        return new RagProperties(
                new RagProperties.Generation(false, URI.create("http://localhost:11434"),
                        "qwen3:8b", 0.0, false, 512, 8192, 4000, Duration.ofSeconds(300)),
                new RagProperties.Embedding(false, URI.create("http://localhost:11434"),
                        "bge-m3", 1024, Duration.ofSeconds(300)),
                new RagProperties.Storage("./data"),
                new RagProperties.LocalModels(false, "./data/models", 2),
                new RagProperties.Chunking(maxTokens, overlapTokens),
                new RagProperties.Retrieval(20, 20, 20, 5, 60));
    }
}
