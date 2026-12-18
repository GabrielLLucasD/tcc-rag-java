package br.com.gabriellucas.tcc.rag.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ModelConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "rag.generation", name = "enabled", havingValue = "true")
    ChatModel chatModel(RagProperties properties) {
        var config = properties.generation();
        return OllamaChatModel.builder()
                .baseUrl(config.baseUrl().toString())
                .modelName(config.model())
                .temperature(config.temperature())
                .topP(1.0)
                .seed(42)
                .numCtx(config.contextWindow())
                .numPredict(config.maxOutputTokens())
                .think(config.thinking())
                .truncate(false)
                .timeout(config.timeout())
                .logRequests(false)
                .logResponses(false)
                .build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "rag.embedding", name = "enabled", havingValue = "true")
    EmbeddingModel embeddingModel(RagProperties properties) {
        var config = properties.embedding();
        if (config.model() == null || config.model().isBlank()) {
            throw new IllegalStateException("Defina OLLAMA_EMBEDDING_MODEL antes de habilitar embeddings.");
        }
        return OllamaEmbeddingModel.builder()
                .baseUrl(config.baseUrl().toString())
                .modelName(config.model())
                .timeout(config.timeout())
                .logRequests(false)
                .logResponses(false)
                .build();
    }
}
