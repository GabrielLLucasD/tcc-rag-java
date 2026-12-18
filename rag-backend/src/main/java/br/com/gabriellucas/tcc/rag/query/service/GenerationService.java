package br.com.gabriellucas.tcc.rag.query.service;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.query.dto.SnapshotUsage;
import org.springframework.stereotype.Service;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
@Service
@ConditionalOnBean(ChatModel.class)
public class GenerationService {
    private final ChatModel model; private final RagProperties properties;
    public GenerationService(ChatModel model, RagProperties properties) { this.model=model; this.properties=properties; }
    public Generated generate(String prompt) {
        var request = ChatRequest.builder().messages(UserMessage.from(prompt)).build();
        long start = System.nanoTime();
        var response = model.chat(request);
        long generationMs = (System.nanoTime() - start) / 1_000_000;
        if (response != null && response.finishReason() == dev.langchain4j.model.output.FinishReason.LENGTH)
            throw new IllegalStateException("Geração truncada pelo limite de saída");
        String answer = response == null || response.aiMessage() == null ? null : response.aiMessage().text();
        if (answer == null || answer.isBlank()) throw new IllegalStateException("Modelo retornou resposta vazia");
        var tokens = response.tokenUsage();
        var usage = tokens == null ? null : new SnapshotUsage(tokens.inputTokenCount(), tokens.outputTokenCount());
        String modelName = response.modelName();
        if (modelName == null || modelName.isBlank()) modelName = properties.generation().model();
        return new Generated(answer.trim(), modelName, answer, usage, generationMs);
    }
    /** generationMs mede a chamada síncrona ao cliente, incluindo espera e transporte HTTP. */
    public record Generated(String answer, String model, String rawOutput, SnapshotUsage usage, long generationMs) { }
}
