package br.com.gabriellucas.tcc.rag.query.dto;

/** Uso de tokens reportado pelo provedor; nulo quando o provedor não informa. Nunca inventar. */
public record SnapshotUsage(
        Integer inputTokens,
        Integer outputTokens) {
}