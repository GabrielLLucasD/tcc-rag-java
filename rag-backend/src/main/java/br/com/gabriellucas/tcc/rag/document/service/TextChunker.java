package br.com.gabriellucas.tcc.rag.document.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import br.com.gabriellucas.tcc.rag.config.RagProperties;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels.Tokenizer;
import org.springframework.stereotype.Component;

/**
 * Divide um segmento de texto em janelas de no máximo {@code rag.chunking.max-tokens}
 * tokens do tokenizador de embeddings (BGE-M3), com sobreposição {@code overlap-tokens}.
 *
 * <p>Regras da tarefa 04: a entrada já vem dividida por página/seção e o overlap vale
 * somente dentro do segmento; o avanço é sempre positivo e a última janela termina no fim
 * do texto, sem gerar sufixos repetidos. A quebra prefere fronteira de parágrafo e, em
 * seguida, de frase; quando nenhuma fica na metade final da janela (por exemplo, uma
 * frase maior que o limite), usa a janela fixa. O texto persistido é sempre o resultado do
 * decode dos tokens da própria janela, normalizado e recontado, de modo que
 * {@code tokenCount} confere com o tokenizador e nenhum caractere se perde na fronteira
 * de tokens.
 */
@Component
public class TextChunker {

    /** Janela pronta para persistência; o ordinal é atribuído na ordem do documento. */
    public record ChunkDraft(String text, int tokenCount, Integer pageStart, Integer pageEnd, String section) {
    }

    /** Unidade de origem: página de PDF ou seção de HTML. */
    public record Segment(String text, Integer page, String section) {
        public Segment {
            Objects.requireNonNull(text, "text");
        }
    }

    private record Window(String text, int tokenCount) {
    }

    private static final String SENTENCE_END = ".!?…";

    private final LocalModels models;
    private final int maxTokens;
    private final int overlapTokens;

    public TextChunker(LocalModels models, RagProperties properties) {
        this.models = Objects.requireNonNull(models, "models");
        RagProperties.Chunking chunking =
                Objects.requireNonNull(properties, "properties").chunking();
        this.maxTokens = Objects.requireNonNull(chunking, "chunking").maxTokens();
        this.overlapTokens = chunking.overlapTokens();
    }

    /** Converte todos os segmentos, na ordem recebida, em janelas prontas para persistir. */
    public List<ChunkDraft> chunk(List<Segment> segments) {
        List<ChunkDraft> drafts = new ArrayList<>();
        for (Segment segment : segments) {
            for (Window window : windows(segment.text())) {
                drafts.add(new ChunkDraft(window.text(), window.tokenCount(),
                        segment.page(), segment.page(), segment.section()));
            }
        }
        return List.copyOf(drafts);
    }

    private List<Window> windows(String segmentText) {
        long[] tokens = models.encode(TextNormalizer.normalize(segmentText), Tokenizer.EMBEDDING);
        List<Window> windows = new ArrayList<>();
        int start = 0;
        while (start < tokens.length) {
            int end = Math.min(start + maxTokens, tokens.length);
            if (end < tokens.length) {
                end = preferBoundary(tokens, start, end);
            }
            Window window = fitWithinLimit(tokens, start, end);
            if (window != null) {
                windows.add(window);
            }
            int next = end - overlapTokens;
            start = next > start ? next : end;
        }
        return windows;
    }

    /**
     * Decodifica a janela, normaliza e reconta; se o round trip exceder o limite, encolhe
     * o fim até o texto caber. Devolve null somente quando a janela não produz texto.
     */
    private Window fitWithinLimit(long[] tokens, int start, int end) {
        String text = decode(tokens, start, end);
        int tokenCount = models.encode(text, Tokenizer.EMBEDDING).length;
        for (int attempt = 0; tokenCount > maxTokens && end > start + 1 && attempt < 64; attempt++) {
            end = Math.max(start + 1, end - (tokenCount - maxTokens));
            text = decode(tokens, start, end);
            tokenCount = models.encode(text, Tokenizer.EMBEDDING).length;
        }
        if (text.isEmpty() || tokenCount > maxTokens) {
            return null;
        }
        return new Window(text, tokenCount);
    }

    /**
     * Recua o fim da janela até a última fronteira de parágrafo ou de frase que ainda
     * deixa pelo menos metade da janela preenchida; sem fronteira utilizável, mantém a
     * janela fixa.
     */
    private int preferBoundary(long[] tokens, int start, int end) {
        String slice = decode(tokens, start, end);
        int paragraph = slice.lastIndexOf("\n\n");
        if (paragraph > 0) {
            int kept = keptTokens(slice, paragraph);
            if (kept > 0 && kept >= maxTokens / 2) {
                return start + kept;
            }
        }
        for (int index = slice.length() - 1; index > 0; index--) {
            if (isSeparator(slice.charAt(index)) && SENTENCE_END.indexOf(slice.charAt(index - 1)) >= 0) {
                int kept = keptTokens(slice, index);
                return kept >= maxTokens / 2 ? start + kept : end;
            }
        }
        return end;
    }

    /** Quantos tokens da janela o texto até o caractere {@code cut} ocupa. */
    private int keptTokens(String slice, int cut) {
        String prefix = TextNormalizer.normalize(slice.substring(0, cut));
        return prefix.isEmpty() ? 0 : models.encode(prefix, Tokenizer.EMBEDDING).length;
    }

    private String decode(long[] tokens, int start, int end) {
        return TextNormalizer.normalize(
                models.decode(Arrays.copyOfRange(tokens, start, end), Tokenizer.EMBEDDING));
    }

    private static boolean isSeparator(char candidate) {
        return candidate == ' ' || candidate == '\n' || candidate == '\t';
    }
}
