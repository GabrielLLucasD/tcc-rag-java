package br.com.gabriellucas.tcc.rag.document.service;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Normalização única do texto extraído, aplicada aos segmentos e a cada janela de trecho.
 *
 * <p>Só o que é estritamente necessário para comparar e persistir texto estável: forma
 * canônica Unicode NFC (evita "a" + acento combinado ser contado como dois caracteres),
 * espaços horizontais excessivos em um só espaço e mais de duas quebras de linha em uma
 * única quebra de parágrafo. Parágrafos e frases são preservados porque a divisão em
 * trechos usa essas fronteiras. Nenhum conteúdo é removido por heurística: não há remoção
 * de HTML, de stop words ou de trechos "suspeitos", e não há OCR.
 */
public final class TextNormalizer {

    private static final Pattern HORIZONTAL_SPACES = Pattern.compile("[ \\t\\f\\u00A0\\u2007\\u202F]+");
    private static final Pattern SPACES_BEFORE_LINE_BREAK = Pattern.compile("[ \\t\\f]+\\n");
    private static final Pattern MANY_LINE_BREAKS = Pattern.compile("\\n{3,}");

    private TextNormalizer() {
    }

    /** Normaliza e remove espaços nas duas pontas; nunca devolve null. */
    public static String normalize(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC)
                .replace("\r\n", "\n")
                .replace('\r', '\n');
        text = HORIZONTAL_SPACES.matcher(text).replaceAll(" ");
        text = SPACES_BEFORE_LINE_BREAK.matcher(text).replaceAll("\n");
        text = MANY_LINE_BREAKS.matcher(text).replaceAll("\n\n");
        return text.strip();
    }

    /** Converte o texto à forma NFC sem alterar espaços; usado para conferir a entrada. */
    public static String toNfc(String raw) {
        return raw == null ? "" : Normalizer.normalize(raw, Normalizer.Form.NFC);
    }
}
