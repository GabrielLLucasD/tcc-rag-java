package br.com.gabriellucas.tcc.rag.evaluation;

import java.net.http.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** Cliente próprio: não cria um segundo bean ChatModel para o gerador. */
@Component
public class OllamaJudgeClient {
    private final EvaluationProperties properties;
    private final HttpClient http;
    public OllamaJudgeClient(EvaluationProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(10)).build();
    }
    public String get(String path) { return exchange(path, null); }
    public String chat(String body) { return exchange("/api/chat", body); }
    private String exchange(String path, String body) {
        var builder = HttpRequest.newBuilder(URI.create(properties.baseUrl().toString().replaceAll("/$", "") + path))
                .timeout(properties.timeout()).header("Content-Type", "application/json");
        if (body == null) builder.GET();
        else builder.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        try {
            var response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) throw new IllegalStateException("Ollama HTTP " + response.statusCode() + ": " + response.body());
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); throw new IllegalStateException("Avaliação interrompida", e);
        } catch (java.io.IOException e) { throw new IllegalStateException("Falha de comunicação com Ollama", e); }
    }
}
