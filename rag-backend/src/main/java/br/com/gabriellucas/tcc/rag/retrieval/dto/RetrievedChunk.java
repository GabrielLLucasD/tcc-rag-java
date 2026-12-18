package br.com.gabriellucas.tcc.rag.retrieval.dto;

import java.util.UUID;

/**
 * Trecho recuperado, compartilhado pelas tarefas de busca (05), fusão (07) e consulta (08).
 * pageStart/pageEnd e section são nulos quando o formato não expõe páginas/seções.
 */
public record RetrievedChunk(
        UUID chunkId,
        UUID documentId,
        String text,
        String sourceName,
        Integer pageStart,
        Integer pageEnd,
        String section,
        double score,
        int rank) {
}