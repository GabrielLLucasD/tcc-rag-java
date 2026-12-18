package br.com.gabriellucas.tcc.rag.localmodel;

import java.util.List;

/** Recurso nativo substituível por dublê nos testes, sem carregar pesos. */
interface ModelEngine extends AutoCloseable {
    long[] encode(String text, LocalModels.Tokenizer tokenizer);
    String decode(long[] tokens, LocalModels.Tokenizer tokenizer);
    int pairLength(String question, String text);
    List<Double> score(String question, List<String> texts);
    String revision();
    @Override void close();
}
