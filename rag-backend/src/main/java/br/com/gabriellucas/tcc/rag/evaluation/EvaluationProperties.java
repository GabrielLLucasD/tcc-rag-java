package br.com.gabriellucas.tcc.rag.evaluation;

import java.net.URI;
import java.time.Duration;
import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("rag.evaluation")
public record EvaluationProperties(boolean enabled, @NotNull URI baseUrl,
        @NotBlank String model, @Min(2048) int contextWindow,
        @Min(256) int maxOutputTokens, @NotNull Duration timeout, int seed) {
    public EvaluationProperties {
        if (maxOutputTokens >= contextWindow) throw new IllegalArgumentException("Janela insuficiente para avaliação");
    }
}
