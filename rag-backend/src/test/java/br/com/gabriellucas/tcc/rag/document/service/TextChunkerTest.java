package br.com.gabriellucas.tcc.rag.document.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import br.com.gabriellucas.tcc.rag.document.service.TextChunker.ChunkDraft;
import br.com.gabriellucas.tcc.rag.document.service.TextChunker.Segment;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;
import br.com.gabriellucas.tcc.rag.localmodel.LocalModels.Tokenizer;
import br.com.gabriellucas.tcc.rag.testsupport.TestRagProperties;
import br.com.gabriellucas.tcc.rag.testsupport.WhitespaceTokenizerDouble;
import org.junit.jupiter.api.Test;

/** Regras da tarefa 04 verificadas com o dublê determinístico da interface LocalModels. */
class TextChunkerTest {

    private final WhitespaceTokenizerDouble tokenizer = new WhitespaceTokenizerDouble();

    @Test
    void splitsFixedWindowsWithOverlapAlwaysAdvancingAndRecountedTokens() {
        TextChunker chunker = new TextChunker(tokenizer, TestRagProperties.chunking(10, 3));

        List<ChunkDraft> drafts = chunker.chunk(
                List.of(new Segment(words(0, 40, "palavra"), 1, null)));

        // Avanço de 7 tokens por janela (10 - 3) e última janela sem sufixo repetido.
        assertThat(drafts).hasSize(7);
        assertThat(drafts.getFirst().text()).isEqualTo(words(0, 10, "palavra"));
        assertThat(drafts.get(1).text()).isEqualTo(words(7, 17, "palavra"));
        assertThat(drafts.getLast().text()).isEqualTo(words(37, 40, "palavra"));
        assertThat(drafts.getLast().text()).endsWith("palavra39");
        for (int index = 0; index < drafts.size(); index++) {
            ChunkDraft draft = drafts.get(index);
            assertThat(draft.tokenCount()).isBetween(1, 10);
            assertThat(tokenizer.encode(draft.text(), Tokenizer.EMBEDDING))
                    .as("tokenCount precisa conferir com o tokenizador").hasSize(draft.tokenCount());
            assertThat(draft.pageStart()).isEqualTo(1);
            assertThat(draft.pageEnd()).isEqualTo(1);
            assertThat(draft.section()).isNull();
            if (index > 0) {
                assertThat(draft.text())
                        .as("janela %d repete a sobreposição de 3 tokens da anterior", index)
                        .startsWith(tail(drafts.get(index - 1).text(), 3));
            }
        }
        assertThat(orderOfWords(drafts)).startsWith(0).endsWith(39);
        for (ChunkDraft draft : drafts) {
            assertThat(orderOfWords(List.of(draft)))
                    .as("palavras em ordem dentro de cada janela").isSorted();
        }
    }

    @Test
    void prefersParagraphBreakInsideTheWindow() {
        String first = "alfa1 bravo2 carlo3 diana4 eva5 fabio6";
        String second = "golias7 helena8 igor9 julia10 katia11 leo12";
        TextChunker chunker = new TextChunker(tokenizer, TestRagProperties.chunking(10, 3));

        List<ChunkDraft> drafts = chunker.chunk(List.of(new Segment(first + "\n\n" + second, 1, null)));

        assertThat(drafts).hasSize(3);
        assertThat(drafts.getFirst().text()).as("primeira janela termina no parágrafo")
                .isEqualTo(first);
        assertThat(drafts.getLast().text()).endsWith("leo12");
    }

    @Test
    void fallsBackToFixedWindowWhenNoSentenceFitsTheSecondHalf() {
        String shortSentence = "Frases curtas aqui.";
        String longSentence = words(0, 25, "extensa") + ".";
        TextChunker chunker = new TextChunker(tokenizer, TestRagProperties.chunking(10, 3));

        List<ChunkDraft> drafts = chunker.chunk(
                List.of(new Segment(shortSentence + " " + longSentence, 1, null)));

        assertThat(drafts.getFirst().tokenCount()).isEqualTo(10);
        assertThat(drafts.getFirst().text())
                .as("não corta na frase curta, que ficaria abaixo da metade da janela")
                .doesNotEndWith("aqui.");
        assertThat(drafts.getLast().text()).endsWith("extensa24.");
    }

    @Test
    void doesNotCarryOverlapBetweenPages() {
        String pageOne = words(0, 12, "primeira") + " conteudo proprio da pagina um";
        String pageTwo = words(0, 12, "segunda") + " conteudo proprio da pagina dois";
        TextChunker chunker = new TextChunker(tokenizer, TestRagProperties.chunking(6, 2));

        List<ChunkDraft> drafts = chunker.chunk(List.of(
                new Segment(pageOne, 1, "Pagina um"),
                new Segment(pageTwo, 2, "Pagina dois")));

        assertThat(drafts).extracting(ChunkDraft::pageStart).contains(1, 2);
        assertThat(drafts).allSatisfy(draft -> {
            assertThat(draft.pageStart()).isEqualTo(draft.pageEnd());
            assertThat(draft.section()).isEqualTo(draft.pageStart() == 1 ? "Pagina um" : "Pagina dois");
        });
        assertThat(firstChunkOf(drafts, 2).text()).startsWith("segunda0")
                .as("a primeira janela da página 2 começa no texto da página 2, sem sobreposição");
    }

    @Test
    void keepsAccentsAndCharactersOutsideBmpWithoutSplittingPairs() {
        String text = "O coração da ação não termina aqui. \uD83C\uDF0D Depois vem outra frase.";
        TextChunker chunker = new TextChunker(tokenizer, TestRagProperties.chunking(5, 2));

        List<ChunkDraft> drafts = chunker.chunk(List.of(new Segment(text, null, "Ação")));

        assertThat(drafts).isNotEmpty();
        assertThat(drafts.stream().map(ChunkDraft::text).collect(Collectors.joining(" ")))
                .contains("coração", "ação", "não", "\uD83C\uDF0D");
        assertThat(drafts).allSatisfy(draft -> {
            assertThat(draft.pageStart()).isNull();
            assertThat(draft.pageEnd()).isNull();
            assertThat(draft.section()).isEqualTo("Ação");
            assertNoUnpairedSurrogate(draft.text());
        });
    }

    @Test
    void producesSingleChunkForShortSegmentAndNoneForBlankSegment() {
        TextChunker chunker = new TextChunker(tokenizer, TestRagProperties.chunking(350, 50));
        String shortText = "Texto curto com acentuação: ação.";

        List<ChunkDraft> drafts = chunker.chunk(List.of(
                new Segment(shortText, 1, null),
                new Segment("   \n\n  ", 2, null),
                new Segment("", 3, null)));

        assertThat(drafts).hasSize(1);
        assertThat(drafts.getFirst().text()).isEqualTo(shortText);
        assertThat(drafts.getFirst().tokenCount())
                .isEqualTo(tokenizer.encode(shortText, Tokenizer.EMBEDDING).length);
    }

    @Test
    void shrinksWindowWhenTokenizerRoundTripExceedsTheLimit() {
        // Dublê hostil: a decodificação devolve um token a mais do que a codificação
        // original, obrigando o ajuste por recontagem a encolher a janela.
        LocalModels inflating = new LocalModels() {
            private final WhitespaceTokenizerDouble delegate = new WhitespaceTokenizerDouble();

            @Override
            public long[] encode(String text, Tokenizer tokenizerType) {
                return delegate.encode(text, tokenizerType);
            }

            @Override
            public String decode(long[] tokens, Tokenizer tokenizerType) {
                return delegate.decode(tokens, tokenizerType) + " excedente";
            }

            @Override
            public RerankResult rerank(String question, List<Candidate> candidates) {
                throw new UnsupportedOperationException();
            }
        };
        TextChunker chunker = new TextChunker(inflating, TestRagProperties.chunking(10, 3));

        List<ChunkDraft> drafts = chunker.chunk(List.of(new Segment(words(0, 40, "palavra"), 1, null)));

        assertThat(drafts).isNotEmpty();
        assertThat(drafts).allSatisfy(draft ->
                assertThat(draft.tokenCount()).isBetween(1, 10));
        assertThat(drafts.getLast().text()).contains("palavra39");
    }

    private static ChunkDraft firstChunkOf(List<ChunkDraft> drafts, int page) {
        return drafts.stream().filter(draft -> draft.pageStart() == page).findFirst().orElseThrow();
    }

    private static String words(int from, int to, String prefix) {
        return IntStream.range(from, to).mapToObj(index -> prefix + index)
                .collect(Collectors.joining(" "));
    }

    /** Últimas {@code count} palavras, usadas para conferir a sobreposição. */
    private static String tail(String text, int count) {
        String[] words = text.split(" ");
        return String.join(" ", java.util.Arrays.copyOfRange(words, words.length - count, words.length));
    }

    private static List<Integer> orderOfWords(List<ChunkDraft> drafts) {
        return drafts.stream()
                .flatMap(draft -> java.util.Arrays.stream(draft.text().split(" ")))
                .filter(word -> word.startsWith("palavra"))
                .map(word -> Integer.parseInt(word.substring("palavra".length())))
                .toList();
    }

    private static void assertNoUnpairedSurrogate(String text) {
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (Character.isHighSurrogate(character)) {
                assertThat(index + 1).as("surrogate alto sem par em %s", text).isLessThan(text.length());
                assertThat(Character.isLowSurrogate(text.charAt(index + 1)))
                        .as("surrogate alto sem par em %s", text).isTrue();
                index++;
            } else {
                assertThat(Character.isLowSurrogate(character))
                        .as("surrogate baixo isolado em %s", text).isFalse();
            }
        }
    }
}
