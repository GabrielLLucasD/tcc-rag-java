package br.com.gabriellucas.tcc.rag.config;

import java.net.URI;
import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuração validada do RAG. Os defaults ficam em application.yml; aqui só é garantida a
 * consistência dos intervalos. Serviços desabilitados por flag não impedem a inicialização.
 */
@Validated
@ConfigurationProperties(prefix = "rag")
public record RagProperties(
        @Valid @NotNull Generation generation,
        @Valid @NotNull Embedding embedding,
        @Valid @NotNull Storage storage,
        @Valid @NotNull LocalModels localModels,
        @Valid @NotNull Chunking chunking,
        @Valid @NotNull Retrieval retrieval) {

    /** Cliente de geração via Ollama. */
    public record Generation(
            boolean enabled,
            @NotNull URI baseUrl,
            @NotBlank String model,
            @DecimalMin("0.0") @DecimalMax("2.0") double temperature,
            boolean thinking,
            @Min(1) @Max(131072) int maxOutputTokens,
            @Min(512) @Max(1048576) int contextWindow,
            @Min(1) @Max(1048576) int maxContextTokens,
            @NotNull Duration timeout) {

        public Generation {
            if (maxOutputTokens > contextWindow) {
                throw new IllegalArgumentException(
                        "rag.generation.max-output-tokens não pode exceder context-window: "
                                + maxOutputTokens + " > " + contextWindow);
            }
        }
    }

    /** Cliente de embeddings via Ollama. */
    public record Embedding(
            boolean enabled,
            @NotNull URI baseUrl,
            String model,
            @Min(1024) @Max(1024) int dimension,
            @NotNull Duration timeout) {
        public Embedding {
            if (dimension != 1024) {
                throw new IllegalArgumentException(
                        "rag.embedding.dimension deve ser 1024, conforme o schema vector(1024)");
            }
        }
    }

    /** Armazenamento local de originais e índices. */
    public record Storage(@NotBlank String directory) {
    }

    /** Arquivos de tokenização e reranking carregados no processo Java. */
    public record LocalModels(boolean enabled, @NotBlank String directory,
                              @Min(1) @Max(32) int threads) {
    }

    /** Divisão em trechos, em tokens do tokenizador de embeddings. */
    public record Chunking(
            @Min(1) @Max(65536) int maxTokens,
            @Min(0) int overlapTokens) {

        public Chunking {
            if (overlapTokens >= maxTokens) {
                throw new IllegalArgumentException(
                        "rag.chunking.overlap-tokens deve ser menor que rag.chunking.max-tokens: "
                                + overlapTokens + " >= " + maxTokens);
            }
        }
    }

    /** Limites da recuperação e fusão de resultados. */
    public record Retrieval(
            @Min(1) @Max(1000) int vectorCandidates,
            @Min(1) @Max(1000) int bm25Candidates,
            @Min(1) @Max(1000) int rerankCandidates,
            @Min(1) @Max(1000) int selectedChunks,
            @Min(1) int rrfRankConstant) {
    }
}
