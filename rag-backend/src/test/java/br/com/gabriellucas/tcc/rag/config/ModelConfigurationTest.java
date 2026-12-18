package br.com.gabriellucas.tcc.rag.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;

/**
 * Confirma que a fábrica de modelos condicionais não impede a inicialização quando os modelos
 * estão desabilitados (nenhum bean ausente que derrube o contexto).
 */
class ModelConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withPropertyValues(
                    "rag.generation.enabled=false",
                    "rag.embedding.enabled=false")
            .withUserConfiguration(ModelConfiguration.class);

    @Test
    void startsWithModelsDisabled() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(ChatModel.class);
            assertThat(context).doesNotHaveBean(EmbeddingModel.class);
        });
    }

    @Test
    void createsChatModelOnlyWhenEnabled() {
        new ApplicationContextRunner()
                .withPropertyValues("rag.generation.enabled=true")
                .withBean(RagProperties.class, () -> defaults())
                .withUserConfiguration(ModelConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ChatModel.class);
                    assertThat(context).doesNotHaveBean(EmbeddingModel.class);
                });
    }

    private static RagProperties defaults() {
        return new RagProperties(
                new RagProperties.Generation(true, URI.create("http://localhost:11434"),
                        "qwen3:8b", 0.0, false, 512, 8192, 4000, Duration.ofSeconds(300)),
                new RagProperties.Embedding(false, URI.create("http://localhost:11434"),
                        "bge-m3", 1024, Duration.ofSeconds(300)),
                new RagProperties.Storage("./data"),
                new RagProperties.LocalModels(false, "./data/models", 2),
                new RagProperties.Chunking(350, 50),
                new RagProperties.Retrieval(20, 20, 20, 5, 60));
    }
}
