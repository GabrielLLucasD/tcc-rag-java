package br.com.gabriellucas.tcc.rag.document.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextNormalizerTest {

    @Test
    void convertsCombiningAccentsToNfcSoThatTextIsCountedConsistently() {
        // "a" + tilde combinante, espaço, "ca" + cedilha combinante + "a" + tilde + "o".
        String decomposed = "a" + "c" + (char) 0x0327 + "a" + (char) 0x0303 + "o";
        // NFC compõe "c"+cedilha em U+00E7 e "a"+tilde em U+00E3
        String composed = "a" + (char) 0xE7 + (char) 0xE3 + "o";

        String normalized = TextNormalizer.normalize(decomposed);

        assertThat(normalized).isEqualTo(composed);
        assertThat(normalized.codePointCount(0, normalized.length()))
                .as("NFC reduz a contagem de caracteres combinantes")
                .isLessThan(decomposed.codePointCount(0, decomposed.length()));
    }

    @Test
    void collapsesExcessiveSpacesAndKeepsParagraphsAndLineBreaks() {
        String raw = "Parágrafo  um\tcom\t\ttab.\r\n\r\n\r\n\r\nSegundo   parágrafo.\u00A0Aqui.";

        String normalized = TextNormalizer.normalize(raw);

        assertThat(normalized).isEqualTo("Parágrafo um com tab.\n\nSegundo parágrafo. Aqui.");
    }

    @Test
    void trimsEdgesAndTreatsNullAsEmpty() {
        assertThat(TextNormalizer.normalize("   \n texto \n  ")).isEqualTo("texto");
        assertThat(TextNormalizer.normalize(null)).isEmpty();
        assertThat(TextNormalizer.normalize("")).isEmpty();
    }

    @Test
    void doesNotRemoveContent() {
        String text = "eMAG 3.1 (abril de 2014) — item 4.2 <b>não</b> & ação.";

        assertThat(TextNormalizer.normalize(text)).isEqualTo(text);
    }
}
