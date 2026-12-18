package br.com.gabriellucas.tcc.rag.testsupport;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import br.com.gabriellucas.tcc.rag.localmodel.LocalModels;

/**
 * Dublê determinístico de {@link LocalModels} para testes de ingestão: cada token é uma
 * palavra com o espaço à esquerda, na convenção dos tokenizadores de sentencepiece. Não
 * depende dos pesos do BGE-M3 e a decodificação é exatamente a inversa da codificação,
 * inclusive para acentos e caracteres fora do BMP.
 */
public final class WhitespaceTokenizerDouble implements LocalModels {

    private static final Pattern TOKEN = Pattern.compile("\\s*\\S+");

    private final Map<Long, String> pieces = new ConcurrentHashMap<>();
    private final Map<String, Long> ids = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong(1);

    @Override
    public long[] encode(String text, Tokenizer tokenizer) {
        if (text == null || tokenizer == null) {
            throw new IllegalArgumentException("texto e tokenizador são obrigatórios");
        }
        List<Long> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(text);
        while (matcher.find()) {
            tokens.add(ids.computeIfAbsent(matcher.group(), piece -> {
                long id = sequence.getAndIncrement();
                pieces.put(id, piece);
                return id;
            }));
        }
        return tokens.stream().mapToLong(Long::longValue).toArray();
    }

    @Override
    public String decode(long[] tokens, Tokenizer tokenizer) {
        StringBuilder text = new StringBuilder();
        for (long token : tokens) {
            String piece = pieces.get(token);
            if (piece == null) {
                throw new IllegalStateException("token desconhecido: " + token);
            }
            text.append(piece);
        }
        return text.toString();
    }

    @Override
    public RerankResult rerank(String question, List<Candidate> candidates) {
        throw new UnsupportedOperationException("reranking não pertence à tarefa 04");
    }
}
