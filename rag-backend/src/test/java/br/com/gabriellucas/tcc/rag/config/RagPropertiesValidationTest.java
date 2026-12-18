package br.com.gabriellucas.tcc.rag.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

/** Validação de intervalos das propriedades conforme CONTRATO. */
class RagPropertiesValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsContractDefaults() {
        assertThat(validator.validate(new RagProperties.Chunking(350, 50))).isEmpty();
        assertThat(validator.validate(new RagProperties.Retrieval(20, 20, 20, 5, 60))).isEmpty();
        assertThat(validator.validate(generation())).isEmpty();
        assertThat(validator.validate(new RagProperties.Embedding(false,
                URI.create("http://localhost:11434"), "bge-m3", 1024,
                Duration.ofSeconds(300)))).isEmpty();
    }

    @Test
    void rejectsEmbeddingDimensionsIncompatibleWithSchemaEvenWhenDisabled() {
        for (int dimension : new int[] {0, 768, 1023, 1025, 1536}) {
            assertThatThrownBy(() -> new RagProperties.Embedding(false,
                    URI.create("http://localhost:11434"), "bge-m3", dimension,
                    Duration.ofSeconds(300)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("vector(1024)");
        }
    }

    @Test
    void rejectsChunkingOverlapNotBelowMaxTokens() {
        assertThatThrownBy(() -> new RagProperties.Chunking(50, 50))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("overlap-tokens deve ser menor");
        assertThatThrownBy(() -> new RagProperties.Chunking(100, 120))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsRetrievalCandidatesOutOfRange() {
        assertThat(validator.validate(new RagProperties.Retrieval(0, 20, 20, 5, 60))).isNotEmpty();
        assertThat(validator.validate(new RagProperties.Retrieval(20, 20, 20, 0, 60))).isNotEmpty();
        assertThat(validator.validate(new RagProperties.Retrieval(20, 20, 20, 5, 0))).isNotEmpty();
    }

    @Test
    void rejectsGenerationOutputBeyondContextWindow() {
        assertThatThrownBy(() -> new RagProperties.Generation(false,
                URI.create("http://localhost:11434"), "qwen3:8b", 0.0, false,
                9000, 8192, 4000, Duration.ofSeconds(300)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-output-tokens");
    }

    private static RagProperties.Generation generation() {
        return new RagProperties.Generation(false, URI.create("http://localhost:11434"),
                "qwen3:8b", 0.0, false, 512, 8192, 4000, Duration.ofSeconds(300));
    }
}
