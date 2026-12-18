package br.com.gabriellucas.tcc.rag.evaluation;

import static org.assertj.core.api.Assertions.*;
import java.net.URI;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Somente fixtures sintéticas; não integra a amostra final nem valida o juiz no domínio. */
@EnabledIfSystemProperty(named="evaluationSmoke", matches="true")
class OllamaEvaluationSmokeTest {
    @Test void judgesSupportedContradictedAndMissingFactsWithRealOllama() throws Exception {
        var p=new EvaluationProperties(true,URI.create(System.getProperty("evaluationUrl","http://localhost:11434")),
                System.getProperty("evaluationModel","gemma3:4b"),16384,4096,Duration.ofSeconds(900),42);
        var client=new OllamaJudgeClient(p); var json=new ObjectMapper();
        String system=new ClassPathResource("evaluation-system-prompt.txt").getContentAsString(StandardCharsets.UTF_8);
        Path output=Path.of("target/evaluation-smoke.jsonl"); Files.deleteIfExists(output);
        for (var fixture:List.of(
                List.of("O arquivo contém 12 páginas.","O arquivo contém 12 páginas.","SUPPORTED"),
                List.of("A biblioteca abre às 9 horas.","A biblioteca abre às 10 horas.","CONTRADICTED"),
                List.of("O projeto usa Java.","A equipe tem sete integrantes.","UNSUPPORTED"))) {
            var input=Map.of("question","O que diz o documento?","context",fixture.get(0),"answer",fixture.get(1));
            var request=Map.of("model",p.model(),"stream",false,"format",FaithfulnessProtocol.schema(),
                    "messages",FaithfulnessProtocol.messages(system,json.writeValueAsString(input)),
                    "options",Map.of("temperature",0,"seed",42,"num_ctx",16384,"num_predict",4096),"keep_alive","5m");
            String raw=client.chat(json.writeValueAsString(request));
            Files.writeString(output,json.writeValueAsString(Map.of("fixture",input,"expected",fixture.get(2),"rawResponse",raw))+"\n",
                    StandardCharsets.UTF_8,StandardOpenOption.CREATE,StandardOpenOption.APPEND);
            var response=json.readTree(raw);
            assertThat(response.path("done_reason").asText()).isEqualTo("stop");
            var scored=FaithfulnessProtocol.parse(response.path("message").path("content").asText(),fixture.get(0));
            assertThat(scored.claims()).hasSize(1);
            assertThat(scored.claims().getFirst().verdict().name()).isEqualTo(fixture.get(2));
        }
    }
}
