package br.com.gabriellucas.tcc.rag.document.entity;

/** Estados de um documento durante ingestão e indexação. */
public enum DocumentStatus {
    PROCESSING,
    EXTRACTED,
    INDEXING,
    READY,
    FAILED
}