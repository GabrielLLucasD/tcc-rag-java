package br.com.gabriellucas.tcc.rag.query.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import br.com.gabriellucas.tcc.rag.testsupport.TestRagProperties;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class GenerationServiceTest {
    private final ChatModel model = mock(ChatModel.class);
    private final GenerationService service = new GenerationService(model, TestRagProperties.chunking(350, 50));

    @Test
    void capturesReportedUsageAndActualModelFromOneCall() {
        when(model.chat(any(ChatRequest.class))).thenReturn(ChatResponse.builder()
                .aiMessage(AiMessage.from("  A Terra orbita o Sol.\n"))
                .modelName("qwen3:8b-revision").tokenUsage(new TokenUsage(123, 9)).build());

        var generated = service.generate("Pergunta e contexto completos");

        assertThat(generated.answer()).isEqualTo("A Terra orbita o Sol.");
        assertThat(generated.rawOutput()).isEqualTo("  A Terra orbita o Sol.\n");
        assertThat(generated.model()).isEqualTo("qwen3:8b-revision");
        assertThat(generated.usage().inputTokens()).isEqualTo(123);
        assertThat(generated.usage().outputTokens()).isEqualTo(9);
        assertThat(generated.generationMs()).isNotNegative();
        var request = ArgumentCaptor.forClass(ChatRequest.class);
        verify(model).chat(request.capture());
        assertThat(request.getValue().messages()).containsExactly(UserMessage.from("Pergunta e contexto completos"));
        verifyNoMoreInteractions(model);
    }

    @Test
    void missingUsageRemainsUnknownRatherThanBeingEstimated() {
        when(model.chat(any(ChatRequest.class))).thenReturn(ChatResponse.builder()
                .aiMessage(AiMessage.from("Resposta" )).build());

        var generated = service.generate("Contexto");

        assertThat(generated.usage()).isNull();
        assertThat(generated.model()).isEqualTo("qwen3:8b");
    }

    @Test
    void preservesZeroAndPartiallyMissingCounts() {
        when(model.chat(any(ChatRequest.class))).thenReturn(ChatResponse.builder()
                .aiMessage(AiMessage.from("Resposta"))
                .tokenUsage(new TokenUsage(0, null)).build());

        var usage = service.generate("Contexto").usage();

        assertThat(usage.inputTokens()).isZero();
        assertThat(usage.outputTokens()).isNull();
    }

    @Test
    void blankResponseFailsInsteadOfBecomingAValidMeasurement() {
        when(model.chat(any(ChatRequest.class))).thenReturn(ChatResponse.builder()
                .aiMessage(AiMessage.from(" \n ")).build());

        assertThatIllegalStateException().isThrownBy(() -> service.generate("Contexto"))
                .withMessage("Modelo retornou resposta vazia");
    }
}
